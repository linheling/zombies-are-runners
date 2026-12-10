# 流场寻路实验（test/flow-field-pathfinding 分支）

> 2026-12-10 · 分支 `test/flow-field-pathfinding` · **默认关闭**（`flowfield.enableFlowField=false`）
> 结论先说：**代码写完了、能编译、能起服、挂钩确实被调用；但"A/B 更低消耗"没有被测出来**，
> 因为测量场地本身出了问题（见 §5）。不要把这份实现当成已验证的优化。

---

## 1. 为什么做这个

`PathFinder` 的预算是 `maxVisitedNodes = FOLLOW_RANGE × 16`，僵尸 `FOLLOW_RANGE = 35` → **每次搜索 560 个节点**
（源码核实：`PathNavigation.java:59`、`Zombie.createAttributes()`）。这个预算把单次搜索截断在约 11 格，
所以远距离的僵尸拿到的是 `canReach() == false` 的部分路径，而同一个玩家被 N 只僵尸追时，那 11 格的走廊
被**独立搜索了 N 次**。

一次从玩家出发的 Dijkstra 把那片区域算一次，N 只僵尸各自从梯度里读路线：成本对 N 是 **O(1)**，
原方案是 **O(N)**。这就是本分支的全部动机。

## 2. 实现

| 类 | 职责 |
|---|---|
| `FlowField`（新） | 一个玩家、一份距离场。从玩家所在列（三个候选高度）做 Dijkstra，扩展用 **vanilla 自己的 `WalkNodeEvaluator`**，成本公式照抄 `PathFinder.findPath`：`g(v) = g(u) + u.distanceTo(v) + v.costMalus`。节点按 `BlockPos.asLong()` 存，**坐标与 costMalus 一律手抄**——`WalkNodeEvaluator` 的 `Node` 是池化复用的对象，不能留引用 |
| `FlowFieldService`（新） | 每个 (level, player uuid) 一份场；重建策略、失效策略、计数器、debug 日志 |
| `FlowFieldSteering`（新） | 僵尸侧：取路线 → 在自己方向上校验 → `setWantedPosition` 驱动 + `ZombieActionLock` 挡住 `MeleeAttackGoal` |
| `ZombiePursuitConfig` | 新增 `flowfield` 段 6 个键 |
| `ZombiePursuitEvents` | 相位 2 里调用 `FlowFieldSteering.steer(zombie)` |
| `ZombieAggressivePathfinding` | 被流场驱动时跳过（`!FlowFieldSteering.isSteered(zombie)`），否则会和 `setWantedPosition` 抢方向 |

### 三条不破坏现有玩法的规则

1. **近战范围外交还给原版**。`FIELD_RANGE = 4` 格内直接放弃流场：那段短距离原版搜索又快又小，
   而且**伤害是原版 `MeleeAttackGoal` 打的**（本 mod 的 `tryMeleeSwing` 只播挥手动画）。用流场一路推到脸上，
   僵尸就只会空挥。
2. **锁，不清**。`ZombieActionLock.lock(zombie, 3)` 挡在 `MeleeAttackGoal.canUse` 之前；导航只在拿到路线时
   `stop()` **一次**。每个 tick 清导航正是 §4.8 修过的老毛病。
3. **拒绝而不是瞎猜**。没有场、没有路线、路线在这个僵尸自己的方向上不合法、或者处于脚本驱动相位
   （爬 / 扒边 / 跑酷 / 爬行 / 蹲 / 病躺）→ 一律丢掉路线让原有代码接管，并计数。

### 方向问题（必须知道）

场是从玩家往外扩的，存的是"从玩家出发的代价"，而僵尸需要"到玩家的代价"。**MC 的通行成本不对称**
（跳上 ≠ 落下、水、门、栅栏），所以：

- 不能直接拿梯度当路线用；
- `FlowField.validate()` 会拿**这只僵尸自己的** `WalkNodeEvaluator` 把整条链走一遍，任何一步它不是合法的后继就整条拒绝；
- 代价是每个僵尸每次取路线多花 `路线长度` 次扩展（约 20~40 次，对比 A* 的 560 次预算，仍便宜一个量级）。

### 重建与失效

- 重建条件：玩家跨了方块 **且** 距上次重建 ≥ `flowFieldMinRebuildTicks`（默认 4）。玩家跑动 0.28 格/tick，
  锚点本来就要几 tick 才变一次，这个量化就是免费的摊薄。
- 方块变更（破坏/放置）→ 该 level 所有场标记 stale，下次访问重建（仍受频率限制）。
- **不做**真正的增量修（LPA*）：这一轮定位清楚了——LPA*/D* Lite 的增量性来自"**搜索者**在动、目标是静止的"，
  而这里动的是**目标（玩家）**。目标移动会让几乎整场的距离都变，精确修复≈全量重建。真正值得增量的是
  **方块变更**（局部拓扑变化），本实现偷懒成整场 stale。这是明确的后续项。

## 3. API 事实（`javap` + NeoForm 源码核实，别再凭记忆）

| 事实 | 出处 |
|---|---|
| `PathNavigationRegion` 在 `net.minecraft.world.level`，不是 `...pathfinder` | 源码包 |
| 构造器 `PathNavigationRegion(Level, BlockPos from, BlockPos to)` | 同上 |
| `NodeEvaluator.prepare(PathNavigationRegion, Mob)`（**两个参数**），`done()`；`prepare` 会清空节点池、设 `currentContext` | `NodeEvaluator.java:26` |
| `getNeighbors(Node[] result, Node node)` → **数组在前**，返回数量（≤32） | `NodeEvaluator.java` |
| 邻居的 `Node.costMalus` 就是"进入该节点"的代价，`< 0` 表示不可通行 | `WalkNodeEvaluator.findAcceptedNode` |
| `Node` 的 `g/h/f/closed/cameFrom` 是公有可变字段，但对象**由 evaluator 池化复用** | `Node.java` / `NodeEvaluator#getNode` |
| `PathFinder` 的松弛公式：`g1 = node.g + distance(node, n1) + n1.costMalus` | `PathFinder.findPath` |
| `MeleeAttackGoal.canUse()` 里 `createPath` 之前有 `lastCanUseCheck` 的 **20 tick** 冷却 | `MeleeAttackGoal.java:35` |
| `Player` **不是** `Mob` → 不能拿玩家当 evaluator 的 mob；需要"形状捐赠者"僵尸 | `Player` 继承链 |

**因此**：`FlowFieldService.donor()` 缓存一只站立的僵尸作为捐赠者（取它的碰撞箱、步高、pathfinding malus），
玩家位置只作为**根节点坐标**（三个高度都播种）。

## 4. 配置（`config/zombies_are_runners-common.toml` 的 `flowfield` 段）

| 键 | 默认 | 说明 |
|---|---|---|
| `enableFlowField` | **false** | 总开关 |
| `flowFieldRadius` | 32 | 场的半边长（节点数随平方增长） |
| `flowFieldMaxNodes` | 12000 | 单次重建的节点上限，到顶即截断 |
| `flowFieldMinRebuildTicks` | 4 | 两次重建的最小间隔（摊薄旋钮） |
| `flowFieldRescanTicks` | 20 | 一只僵尸保留路线的时长 |
| `debugFlowField` | false | 每 200 tick 打 `builds / expansions / steers / fallbacks / fields / nodes` |

## 5. 验证状态（重要，别误读）

**已验证：**

- `build --offline` 通过；`runServer` 到 `Done`，0 ERROR，10 个 mixin 全部应用（含 `MeleeAttackGoalLockMixin`）。
- 30 只僵尸 + 假玩家（无敌）的场地上，`FlowFieldSteering.steer()` **确实每 tick 被调用**
  （实测 t=100~300 共 1697/1785/1785 次），且**全部落在"配置关闭"这条早退分支上**（原因计数器 `[1079,0,0,…]`），
  与 `enableFlowField=false` 一致 —— 说明挂钩位置正确、相位机（`phase==2`）确实是追击状态。
- 配置在运行期用 `ModConfigSpec.BooleanValue#set(true)` 生效（`cfgField=true` 被读到）。

**没验证（阻塞在这个点上）：**

- **A/B 能耗对比。** 场地里跑到 t≈350 之后，`EntityTickEvent.Post` 对全部 30 只僵尸**完全不再投递**
  （探针计数器 `tickEntries` 从 1785 直接落到 0，而同期的 `ServerTickEvent.Post` 仍在跑、实体仍在场、
  假玩家满血无敌）。也就是说基线相位自己塌了，没有可对比的"原方案开销"。
  未定位。三个假设都排除了：目标死亡（加了 `setInvulnerable`，血量恒 20）、僵尸死亡（`alive=30`）、
  互相打架（`enableZombieFights=false`，`fighting=0`）。
- **基线本身也不是目标场景。** 塌掉之前测到的原版寻路量只有 **3.4k~4.6k 方块查询/tick**（30 只僵尸），
  而 HANDOVER §4.10 的"目标不可达"场景是 **344k/tick（60 只）**。这个平地+可达目标的场地上，原版 A\*
  本来就没什么活干，即使测通也证明不了什么。

**下一步（按性价比）：**

1. 先解决"t≈350 之后实体 tick 消失"：在 `EntityTickEvent.Post` 里对**非僵尸**实体也计数，看是全部实体停 tick
   还是只有这批僵尸；再看它们是否被 `discard` 过（`isRemoved()`）却仍被空间查询返回。
2. 把场景换成 HANDOVER §4.10 那种"目标站在柱子顶、僵尸够不到"的地形，并把 `enableMod` 的开/关做成相位，
   这样才有 344k/tick 量级的基线可比。
3. 那时再谈 `flowFieldRadius` / `minRebuildTicks` 的盈亏平衡：按 §1 的公式，
   盈亏点是 `A(r) < R × 560 × T`（`R` = 每 tick 搜索次数，`T` = 重建间隔）。

## 6. 代码里留着的已知简化

- `FlowField` 的 Dijkstra **没有启发式**（多目标没法用），所以同样覆盖范围下它扩展的节点数比一次 A\* 多。
  这正是 §5 第 3 条要做量化的地方。
- 场的根是玩家所在列的三个高度，不是 `WalkNodeEvaluator#getStart()`（那个要用 Mob）。玩家站姿异常
  （骑乘、水里、空中）时根可能落空，表现为该 tick 没有路线 → 回退原版，不会崩。
- `donor` 只按"站立高度 ≥ 1.9"选，攀爬/爬行中僵尸的形状差异没有进场的构建。
