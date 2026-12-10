# 交接文档 — Zombies Are Runners（NeoForge 1.21.1）

> 最后更新：2026-12-11 · 交接人：白鸟 织（Shiori Ori）
> 项目根：`D:\C\MC\mods\projects\zombies-are-runners`
> 当前产物：`build\libs\zombies_are_runners-1.7.1.jar`（约 27.7 MB）。**jar 不是字节可复现的**——manifest 的 `Implementation-Timestamp` 是构建时刻，每次 `build` 哈希都会变，所以哈希只能标记"某一次构建"，不能当指纹（见 §8 第 16 条）。
> 发布产物 `D:\C\MC\mods\dist\zombies_are_runners-1.7.1-neoforge-1.21.1.jar`（1.7.0 的 dist 产物已被它取代）

---

## 1. 这是什么

把 Forge 1.20.1 的 *Zombies Are Runners* 移植到 **NeoForge 1.21.1**。

mod 的核心玩法：僵尸会追人、会破门破玻璃、会爬栅栏翻墙、会跑酷跳跃、会成群结队，还有若干变种僵尸（Ceda / Clown / Riot / Worker / Jimmy Gibbs / Fallen Survivor）和"病僵尸"姿态系统。

| 项 | 值 |
|---|---|
| modId | `zombies_are_runners` |
| 资源命名空间 | `zombie_pursuit`（沿用原版，**不要改**，否则所有贴图/音效路径失效） |
| 版本 | 1.7.1（上游 1.7.0 + 移植侧寻路两轮优化） |
| Minecraft | 1.21.1（`minecraft_version_range=[1.21.1,1.21.2)`） |
| NeoForge | 21.1.249 |
| 构建 | moddev 2.0.144 · Gradle 9.2.1 · JDK 21（Microsoft OpenJDK 21.0.9） |
| 规模 | 84 个 java 文件 / 13,554 行 / **10 个 mixin**（清单见 `zombies_are_runners.mixins.json`） |

**构建靠离线缓存**：`maven.neoforged.net` 在本机被 DNS 污染（解析到 Twitter/Facebook 网段，TCP443 超时），但 NeoForm 构件已在全局 Gradle 缓存里，所以：

```
mc_gradle { projectDir: "...\zombies-are-runners", task: "build", args: ["--offline", "-q"] }
```

冷构建约 15 s。**不要**在没有 `--offline` 的情况下指望它自己拉依赖——会卡在 NeoForge 仓库上。

---

## 2. 目录与产物

```
zombies-are-runners/
├─ src/main/java/com/example/zombiepursuit/     77 个类（见 §3）
│  └─ mixin/                                    9 个 mixin
├─ src/main/resources/
│  ├─ META-INF/neoforge.mods.toml               mod 元数据 + 依赖 + mixin 声明
│  ├─ zombies_are_runners.mixins.json
│  ├─ assets/zombie_pursuit/                    贴图 / 音效 / 着色器 / 唱片模型
│  └─ data/zombies_are_runners/tags/block/      climbable / see_through / reach_through
├─ libs/                                        sable.jar + sable-companion.jar（compileOnly）
├─ run/                                         开发服务器（eula.txt 已置 true）
├─ README.md                                    玩家向说明（功能 + 配置）
├─ PORTING.md                                   移植技术笔记 §0–§13（踩坑全在这里）
└─ HANDOVER.md                                  本文件
```

`libs/README.md` 记了 Sable jar 的许可证（PolyForm Shield）与 **compileOnly 红线**：绝不能打进产物。

---

## 3. 代码地图

按"改哪里要动哪些文件"组织。所有类都在 `com.example.zombiepursuit`。

### 3.1 骨架

| 类 | 职责 |
|---|---|
| `ZombiePursuitMod` | `@Mod` 入口（`IEventBus, ModContainer` 构造），注册 Data/Sounds/Items/Particles/Network，注册 `zombieBehaviorEntities` 等配置 |
| `ZombiePursuitEvents` | **主 tick 循环**。每只僵尸每 tick 的相位机：告警停顿 → 追击 → 冷静；燃烧恐慌；`isChasing()` 是很多模块的总开关 |
| `ZombiePursuitData` | 附件：`STATE`（落盘）、`SYNCED`（落盘 + `sync(COMPOUND_TAG)`）。门面 `Sync` 提供 `hasItem/define/get/set`；**`set` 值没变就不写**，避免每 tick 发包 |
| `ZombieChannel` | 同步通道 key（`flag` / `counter` / `of`），替代原版的 `SynchedEntityData#define` hack |
| `ZombiePursuitConfig` | 全部配置（§5） |

### 3.2 移动能力

| 类 | 负责 | 备注 |
|---|---|---|
| `ClimbShared` | 攀爬公共件：`faceYaw` / `freeze` / `yawOf` / **朝向锁** | 所有朝向写入的唯一入口，见 §4.3 |
| `ZombieClimbing` | 攀爬上墙（Grab → Scale → Mantle → Descend 四相位） | 只沿世界坐标四正向 + 斜向找可爬列（§4.2） |
| `ZombieLedgeGrab` | 悬边 / 扒边 | 与 `ClimbShared.faceYaw` 共用朝向锁 |
| `ZombieParkour` | 跑酷跳跃 | 跳跃中禁止别人改朝向 |
| `ZombieStepUp` | 抬脚 | `STEP_HEIGHT = 1.125`，见 §4.4 |
| `HuskCrawl` | 爬行（尸壳距离爬 + **所有僵尸钻低洞**） | 持有 `CRAWL_TICKS` 同步通道，动画也读它 |
| `ZombieSqueeze` | 人群挤压（蹲 / 匍匐） | 提供 duck/prone 两级箱子 |
| `ZombieSwim` | 人形游泳（默认关） | `enableHumanSwimming=false` |
| `ZombieAggressivePathfinding` | 贴墙时直接推 `deltaMovement` | 原版寻路搞不定的场景（栏杆/玻璃/低洞）靠它 |
| `ZombieHearing` | **循声**：破块 / 放块 / 奔跑吸引僵尸（§4.1） | 无视视线 |

### 3.3 方块判定（Sable 兼容层）

| 类 | 职责 |
|---|---|
| `StructureProbe` | **唯一对外入口，不含任何 Sable import**：`stateAt / solidAt / surfaceY / blocksMotionAt / hasFluidAt / canOccupy`；每 tick 线程内缓存 `(Level, tick, BlockPos)` |
| `SableStructureAccess` | **唯一含 Sable 类型的类**（懒加载，`dev/ryanhcode/*`） |
| `ZombiePursuitTags` | `CLIMBABLE` / `SEE_THROUGH` / `REACH_THROUGH` 三个 TagKey + 名字兜底 + `PATH_CACHE` |

改造过的调用点（约 20 处）：`ClimbShared`、`ZombieClimbing`、`ZombieLedgeGrab`、`ZombieParkour`、`ZombieAggressivePathfinding`、`ZombieReach`、`ZombieSqueeze`、`HuskCrawl`、`ZombieSickness`、`SickPose`。

### 3.4 内容 / 表现

`ZombiePursuitModel`（两个渲染器共用）+ `FreshStyle` / `BurnPose` / `SickPose` / `ClimbPoseApplier` / `ClimbAnim` 负责动画；`SoundController` / `*MusicManager` 负责音效与 BGM；`DiscLoot` / `DiscHorde` / 三首唱片；`ZombieSickness` / `SickPose`（914 行，病僵尸姿态）；变种僵尸各一个类。

---

## 4. 本次交接期做的六件事（按时间）

### 4.1 循声机制（新功能）

`ZombieHearing`（GAME bus）：

| 噪声源 | 事件 | 默认半径 |
|---|---|---|
| 破坏方块 | `BlockEvent.BreakEvent` | 24 |
| 放置方块 | `BlockEvent.EntityPlaceEvent` | 18 |
| 奔跑 | `PlayerTickEvent.Post` + `isSprinting() && onGround() && !潜行`，每 10 tick | 12 |

两档反应：**≤ `lockOnRadius`(12)** 直接锁敌（不看视线）；**半径内其它**只记声源坐标，僵尸自己走过去查看 8 秒。

**关键坑**：`setTarget` 一个 tick 就被清掉——僵尸的 `NearestAttackableTargetGoal(this, Player.class, true)` 里 `mustSee=true`，看不见的目标下一次 `TargetGoal.stop()` 就 `setTarget(null)`。所以用 `HEARD`（僵尸 UUID → (Player, until)，瞬时、不落盘）**每 tick 重申**。

验证：干净存档 + 夜晚，6 格锁定并贴脸、18 格走过去（18.85→14.99）、40 格无反应。

### 4.2 爬行钻低洞（新功能）

任意僵尸遇到 1 格 / 1.5 格高的洞会缩到 **0.6 × 1.0** 爬过去，用尸壳的爬行动画；出洞按 1.0 → 1.5 → 1.95 站起。

- 判定 `HuskCrawl.shouldCrawlThroughGap`：前探 0.55 / 0.9 格，「站立箱进不去 && 爬行箱进得去」就爬；洞里只要站不起来就一直爬。
- `ZombieAggressivePathfinding` 新增分支：`HuskCrawl.isUnderLowCeiling` 时直接推，因为原版寻路不会给 1.95 高的实体规划 1 格高的路。
- **动画零改动**：`ZombiePursuitModel` 本来就每帧读 `HuskCrawl.amount()`，箱子一变动画自动跟上。

验证：封闭 9×1×2 走廊，`bb 1.95 → 1.00 → 过卡口 → 1.50 → 1.95`。

### 4.3 转圈 + 该爬不爬 + 探针越权（修 bug）

**转圈**：两套系统每 tick 各写一次 yaw、方向相反 → 20 Hz 互怼。
- `ZombieAggressivePathfinding#push` 朝目标**瞬间** `setYRot`
- `ClimbShared#faceYaw`（爬 / ledge / reach / 病靠墙）朝要抓的东西转 ≤25~35°

修法：`ClimbShared` 加**朝向锁**（`FACING_LOCK_TICKS = 4`，`WeakHashMap<Mob, expiry>`）：`faceYaw` 写完上锁，`push` 在锁内只推速度不写 yaw，跑酷跳中同样不写。

**该爬不爬**：`ZombieClimbing.tryStart` 只沿世界坐标四正向找可爬列，而物理结构上的栏杆极少正好落在世界轴上。修法：四向失败后补斜向 `planFor(zombie, sx, sz)`。

**探针越权**：`StructureProbe` 原来无条件优先子级方块。子级世界 AABB 是整个盒子，对**贴地放**的结构来说盒子里还含地形位置 → 僵尸站在旁边地面，探针却报"船体方块"。修法：`sample()` 先看世界方块，**世界方块 `blocksMotion()` 就直接用世界**，只有空气/水/草这类才问子级。无 Sable 时行为完全等于原版。

### 4.4 步高 1.1 → 1.125

`ZombieStepUp.STEP_HEIGHT = 1.125F`（Sable 采样网格第 18 格 = 18 × 0.0625）。Sable 的抬脚探测会把实体盒每边放大 0.05、按 0.0625 步长只测到 `<= 步高`，恰为 1.0 时永远卡在 1 格台阶上。实测 `stepHeight before=0.6 after=1.125`。

### 4.5 修掉一个一直存在的致命 bug：尺寸 mixin 是死的

1.21.1 的 `LivingEntity#getDimensions(Pose)` 是 **`final`** 且**重写了** `Entity` 的同名方法。原先三个 mixin 都挂 `@Mixin(Entity.class)` 注入 `getDimensions` → **对任何生物都不执行**，所以移植版里尸壳爬行 / 病躺 / 人泳的碰撞箱从来没变过（动画在演、箱子没动）。

修法：新增 `mixin/LivingEntityDimensionsMixin`（`@Mixin(LivingEntity.class)`，final 方法可注入、只是不能被覆盖），一条优先级链：

| 优先级 | 姿势 | 箱子 |
|---|---|---|
| 1 | `ZombieSqueeze.isProne` 匍匐 | 0.6 × 0.5 |
| 2 | `HuskCrawl.isLow` 爬行 | 0.6 × 1.0 |
| 3 | `ZombieSqueeze.isDuck` 蹲 | 0.6 × 1.5 |
| 4 | `ZombieSickness.isLow` 病躺 | bodyWidth × bodyHeight |
| 5 | `ZombieSwim.isHumanSwimmer` 人泳 | 0.6 × 0.6 |

`HuskCrawlMixin` / `SickLieMixin` / `ZombieSwimEyeHeightMixin` 只留 `getEyeY` / `getEyeHeight`（这两个确实声明在 `Entity` 上）。

### 4.6 方块标签化（更早）

`instanceof FenceBlock/WallBlock/IronBarsBlock` 全换成 block tag，自动适配其他 mod 的栅栏/墙：

| 标签 | 直接条目 | 运行时展开 |
|---|---|---|
| `zombies_are_runners:climbable` | `#minecraft:fences` `#c:fences` `#minecraft:walls` `#minecraft:climbable` `minecraft:iron_bars` | 47 |
| `zombies_are_runners:see_through` | 玻璃族 + 铁栏杆等 | 59 |
| `zombies_are_runners:reach_through` | 栏杆 / 玻璃（可隔空打） | 36 |

扩展方式：往对应 json 的 `values` 里加方块或标签 id 即可，**不用改代码**（`ZombiePursuitTags.PATH_CACHE` 会缓存路径查询）。

### 4.7 病僵尸待机动画整条链路是死的（2026-12-03 修）

**症状**：呕吐 / 坐下 / 躺下（以及抱胃、抱头、靠墙）一个都不播。

**根因**：`ZombieSickness.DATA` 和 `ClimbAnim.DATA` 都声明成 `ZombieChannel.counter("DATA")`。
1.20.1 的 `defineId` 每次给一个**新数字 id**，同名字段互不相干；移植把通道改成**按名字存在同一个
`CompoundTag`** 里，于是两个系统抢同一个槽位，**15 个声明只剩 14 个独立 key**：

- 病发第一 tick `begin()` 把 `DATA = type | …` 写进去（type 1–6 落在低 4 位）；
- 下一 tick `canBeSick()` 里的 `ClimbAnim.state(z) == 0` 读到 `DATA & 15` = **自己的病类型** → 判定"被打扰" → `stop()`；
- 就算没被停，模型里 `climbState != 0` 也会把 `SickPose.apply` 换成攀爬姿势分支。

**修法**：`ZombieSickness.DATA` 的 key 改成 `"SICK"`；`ZombieChannel` 加 `USED_KEYS` 唯一性检查（撞车时打 ERROR，不再静默合并）。

**验证**（临时探针 + 真机，跑完已删）：

| 场景 | 修前 | 修后 |
|---|---|---|
| 8 只僵尸 150 s，单次病发最长存活 | **1 tick**（5 次病发全部 1 tick） | 2741 ticks |
| 病发期间 `ClimbAnim.state` 非零的次数 | 必然非零（就是病类型） | **0** |
| 客户端读到的 `type/progress` | — | 与服务端一致（`type=4,p=1.00`） |
| 客户端碰撞箱 | — | 躺 `bb=0.50`、坐 `bb=1.00`（`LivingEntityDimensionsMixin` 客户端也生效） |
| 视觉 | 无 | 截图见躺着 + 呕吐粒子（黄绿） |

**同日追加**：顺着"客户端动画输入读 `STATE`"这条线查下去，`HuskCrawl.amount` / `ZombieSqueeze.amount` /
`ZombieSqueeze.duckAmount` 的 `prev/curr` 其实是**客户端自己每 tick 从同步计数重算的**（`ClientLevel` 也发
`EntityTickEvent`），所以客户端渲染没问题；真坏的是**服务端**那侧恒为 0，使
`ZombieSickness.canBeSick` 的"爬行中不发病"守卫失效。已改：服务端分支直接读原始计数，客户端分支不动。
这一条**只做了构建 + 启动装载验证**，没有实机跑爬行。

### 4.8 大量僵尸锁定"够不到的玩家"时 MSPT 峰值（2026-12-03 修）

**症状**：数十只僵尸锁定一个站高处（柱子/墙后）的玩家时，mspt 周期性尖峰。

**测法**：临时探针（60 只僵尸 + `FakePlayer`），分 9 个阶段用**运行期 config 开关**逐项关掉模块，
`ServerTickEvent.Pre→Post` 直接量每 tick 墙钟时间。柱子高 5 格（超出 `maxRise≈3.09`，抓不到边）。

**修前**（柱子场景，全开）mean 9.34 / p50 8.63 / p95 14.93 / max 23.66 ms；逐项关闭的归属：
**aggressive pathfinding −2.45 ms**、ledge grab −0.31、parkour −0.55、climbing ≈0。

**根因**：`ZombieAggressivePathfinding.push()` 每 tick 都调 `zombie.getNavigation().stop()`。
`stop()` 把 path 置空 → `MeleeAttackGoal.canContinueToUse()` 变 false → 下一 tick `canUse()` 重新 `moveTo()`
→ **一次完整 A\***。目标够不到时这个 A\* 会搜完整个节点预算还是失败，于是「每 tick 每只僵尸一次全量寻路」，
几十只叠起来就是尖峰。另一个放大器是两个 `tryStart` 都用 `(tickCount & 1) == 0` 做节流：僵尸同 tick 生成
→ 全部僵尸在**同一个 tick** 扫描，尖峰变成整齐的方波。

**改动**：

| 文件 | 改动 |
|---|---|
| `ZombieAggressivePathfinding` | `stop()` 改为每 `STOP_INTERVAL=10` tick 一次（按 `getId()` 抖动 0–3 tick），速度推动仍然每 tick |
| `ZombieLedgeGrab` | 找不到可抓的边时设 `FAIL_COOLDOWN(80)+rand(40)` 冷却——以前这条路径**完全没有退避** |
| `ZombieLedgeGrab` / `ZombieClimbing` | 节流相位改成 `(tickCount + getId())`，把一伙僵尸拆到不同 tick |

**修后**（同一探针、同一场景）：mean **6.24** / p50 5.94 / p95 **8.41** / max **13.73 ms**；
"全开"与"关掉 aggressive pathfinding"的差距从 2.45 ms 收到 0.27 ms，说明寻路抖动基本消失。
地面（可达）场景 mean 也从 18.78 降到 13.01（该阶段 JIT 冷、且僵尸挤在玩家身上，噪声大）。

> 说明：这次只保证**能正常加载**（clean build + `runServer` 到 `Done`，0 异常）。攀爬/跳跃/推墙的**手感**
> 没有实机验证，尤其是 `push` 现在每 10 tick 才断一次寻路，僵尸中途可能会沿原路径绕一小段——下次进游戏
> 第一件事是看这个。

### 4.9 性能优化第二轮：小丑扫描 / 热路径减负（2026-12-03）

测法：临时探针 = 60 只僵尸锁 `FakePlayer`，**ABBA 相位设计**（无小丑/有小丑/有小丑/无小丑）抵消 JIT 漂移，
末段固定一个 `P` 相位做跨 jar 参照，最后一段 `M` 把 `enableMod` 关掉量 mod 真实占比。**复用同一个世界**
（探针开局 `discard` 旧僵尸），否则世界生成噪声会盖过一切。GC 用 `-Xlog:gc`，归因用 JFR。

**P0 — `ClownZombie` 每 tick 全场扫实体（已修）**

`tickClown` 没有节流，每个小丑每 tick 要么跑一次 `clearAttract`（半径 +8 ≈ 38 格的 `getEntitiesOfClass`），
要么跑**两次** 30 格半径的扫描；而且扫描内层对每个 attracted 僵尸都重新 `navigation.moveTo(...)`（= 一次
完整 A\*）。修法：整段扫描按 `(tickCount + getId()) % 8` 节流；`moveTo` 只在 `navigation.isDone()` 时才发。

ABBA 实测（12 个小丑）：修前有小丑 − 无小丑 = **+0.78 ms**；修后 = **+0.06 ms**（13.06 vs 13.00）。

**P2 — 热路径减负**

| 改动 | 结果 |
|---|---|
| `SoundController.setAmbientTimer` 原来用反射找 `Mob.ambientSoundTime`（`getDeclaredField` 沿继承链抛 3 次 `NoSuchFieldException` + `setAccessible`），而**这个字段是 public**。改成直接赋值 | 代码干净、少一条反射依赖；**实测无可测收益**——HotSpot 的 `OmitStackTraceInFastThrow` 早把热路径异常优化掉了 |
| `ZombiePursuitTags` 把方块分类（climbable/see_through/reach_through/glass）按 `Block` 记忆化成 4 个 bit，`TagsUpdatedEvent` 时清缓存 | 严格更少工作（4 次标签探测 → 1 次 map 查询），但**实测在噪声内**：JFR 里 `BlockStateBase.is(TagKey)` 的 614 个采样中有 **598 个来自原版 `NodeEvaluator.isBurningBlock`（A\*）**，只有 ~3% 是我们的 |

**P3 — 把 26 个 per-tick 订阅器收敛成一个 dispatcher：判定不做**

JFR 归因显示，追击中的 60 只僵尸，剩余开销的构成是：原版 A\* 的标签探测 ~19%、原版碰撞/AABB 迭代
（`BlockCollisions`、`AbortableIterationConsumer`）~9%、我们自己的 NBT 读取（`Objects.hashCode` +
`HashMap.getNode`）~4%。dispatcher 只能砍掉最后那块的**调用开销**（instanceof/配置/取 tag 的重复），
上限 ~4%，而它要动 26 个文件的入口顺序（其中两个是 `priority = LOWEST`，顺序敏感）。**收益不抵风险，暂不做。**

**测量环境注意**：这台机器负载会漂（同一 jar 的 `M` 相位在两次运行间从 8.87 漂到 12.61 ms，+40%）。
**跨轮绝对数不可信**，只有同一轮内的相位差（P vs M、C vs B）可用。要跨 jar 比，请用同一轮的 `P` 相位，
并把宿主负载一起记下来。

### 4.10 每 tick 的方块探测量（2026-12-04 实测）

**为什么要分两个来源**：原版寻路**不走** `Level.getBlockState`——它通过 `PathNavigationRegion` 直读
chunk section。所以只统计 `Level` 会漏掉 A\* 的全部开销。做法：两个临时 mixin 分别计数
`PathNavigationRegion#getBlockState` 与 `Level#getBlockState`，再配上 `StructureProbe` 的 5 个计数器。

场景：60 只僵尸，目标放在 5 格高的柱子顶（够不到），关掉自然刷怪，测 240 tick。

| 来源 | mean / tick | p50 | p95 | max | 每只每 tick |
|---|---|---|---|---|---|
| **原版寻路 `PathNavigationRegion`** | **344,487** | 334,953 | **582,060** | **1,029,486** | 5,741 |
| 其它 `Level.getBlockState` | 37,539 | 37,446 | 38,194 | 40,659 | 626 |
| ├ 我们 `stateAt` | 15,911 | 15,888 | 16,263 | 16,517 | 265 |
| ├ 我们 `canOccupy` | 2,526 | 2,960 | 3,218 | 3,341 | 42 |
| └ 我们 `solidAt` / `fluidAt` / `surfaceY` | 390 / 328 / 5 | — | — | — | 12 |

**结论**：

1. 同时追击 60 只僵尸时，原版寻路每 tick 打 **34 万次**方块查询，**占全部方块查询的 90%**；p95 58 万、
   max 103 万——这就是 mspt 峰值的直接来源。我们自己的探针合计 1.9 万/tick，只占 **5%**。
2. 对照：mod 关掉（僵尸平静游荡）寻路降到 9.5 万/tick。**追击本身 +25 万/tick**，和"目标够不够得到"无关
   （柱子场景 344,487 vs 地面场景 344,824，几乎一模一样）。
3. `stateAt` 每只 265 次/tick **高于**读代码能对上的量（`ZombieAggressivePathfinding.findObstacle` 约 24 次），
   而 `solidAt` 只有 6.5 次 → 说明还有一处循环在只调 `stateAt`，尚未定位。想再降 mod 自身开销，这是第一个要查的点。
4. 所以：**优化我们自己的方块探测最多省 5%**；要动那 90% 得走 Lithium 的 `BlockState→PathType` 记忆化
   （原文档引用的 `reports/zombie-ai-opt/` 三份调研**已丢失**——2026-12-10 接手时该目录不存在，只剩本节结论）。

**测量口径的坑**：相位 C（NoAI）仍统计到 4.4 万寻路量，因为复用世界时只 `discard` 了僵尸，残留的骷髅/蜘蛛
还在寻路——绝对基线偏大，只有"追击增量"（A − B）是干净的。

### 4.11 装 Lithium 实测（2026-12-04）

`lithium-neoforge-0.15.4+mc1.21.1.jar`（Modrinth，774 KB，sha256 `488F3321…`）放进 `run/mods`，用 §4.10 的探针
重测。**和现有 9 个 mixin 无冲突**（`Lithium 0.15.4+mc1.21.1` 与 `Zombies Are Runners 1.7.0` 同时加载，
`Done (1.162s)`，0 ERROR / 0 mixin 失败）。

| 相位 A（60 只僵尸追击） | 无 Lithium | 有 Lithium | Δ |
|---|---|---|---|
| 寻路方块查询 / tick | 438,188 | 441,001 | **+0.6%** |
| tick **CPU** 时间 | 46.42 ms | **34.52 ms** | **−25.6%** |
| tick 墙钟 | 47.61 ms | 36.58 ms | −23.2% |
| **每次查询的 CPU** | 105.9 ns | **78.3 ns** | **−26%** |
| 相位 B（mod 关、平静）CPU | 18.50 ms | 13.99 ms | −24.4% |

**结论**：Lithium 把 tick CPU 砍了约 25%，但**方块查询次数一次没少**。收益全部来自"每次查询更便宜"——
它的 `BlockState → PathType` 记忆化正好消掉 JFR 里那 23% 的 `BlockState.is(TagKey)` / `SetN.probe`。
这也反向印证了 §4.10 的归因是对的。

**测量方法上的教训**（下次照做）：

1. **墙钟在这台机器上不可用于 <20% 的差异**：同一 jar 连跑两次 "无 Lithium"，A 相位墙钟 40.59 vs 47.98 ms
   （差 18%），寻路查询量也在 392k / 438k / 437k 之间漂（差 12%）——僵尸挤堆是混沌的。
2. 改用**服务端线程 CPU 时间**（`ThreadMXBean.getCurrentThreadCpuTime()`，注意 Windows 上量化粒度约 15.6 ms，
   单 tick 值不可信、但 240 个样本的均值可用）。
3. 再用**归一化指标**（`CPU ÷ 寻路查询数`）把场景漂移除掉，两个相位分别给出 −26% / −23%，互相印证。

### 4.12 FOLLOW_RANGE 35→24 实测（2026-12-04）

**先纠正一个前提**：`maxVisitedNodes` 在 `PathNavigation` **构造时算一次**并烘进 `PathFinder`
（`int i = Mth.floor(FOLLOW_RANGE * 16)`，`PathNavigation.java:59`）。运行期改属性只影响**每次调用的搜索区域**
（`i = followRange + 16`，103³ → 81³），不影响节点预算——要复现预算必须 `setMaxVisitedNodesMultiplier`。
所以测了三个变体，各 3 轮交替（消 JIT 漂移），场景同 §4.10：

| 变体 | tick CPU | A\*/tick | 方块查询/tick | **查询/A\*** |
|---|---|---|---|---|
| A follow 35 / budget 560（基线） | 26.65 ms | 9.61 | 339,859 | 35,382 |
| B follow 24 / budget 384（两个效应都开，= 真去改属性） | 24.17 ms | 9.59 | 303,110 | 31,605 |
| C follow 35 / budget 384（**只动预算，不碰追击距离**） | 24.69 ms | 9.40 | 313,299 | 33,301 |

- **B vs A**：查询/A\* **−10.7%**，查询/tick −10.8%，CPU −9.3%
- **C vs A**：查询/A\* **−5.9%**，查询/tick −7.8%，CPU −7.4%
- **A\* 次数三种变体都是 9.6/tick** —— 这个旋钮减的是"每次搜索的工作量"，不是搜索次数

**结论**：

1. `FOLLOW_RANGE` 35→24 实测只省 **~10%**，远低于"节点 560→384 = −31%"的算术预期——因为搜索多数情况下先被
   可达空间/区域边界截断，并没有跑满预算。
2. 其中**大约一半（−5.9%）来自纯预算收缩**，可以用 `PathNavigation.setMaxVisitedNodesMultiplier()`（public API，
   不需要 mixin）**按需**做：正常追击给 1.0，目标持续不可达时降到 0.686。这样子**零玩法改动**，比改 FOLLOW_RANGE
   （会把僵尸的索敌距离从 35 降到 24，和 `memoryDistance=64` 的长记忆设计冲突）划算得多。
3. **风险**：预算 0.686 是在"目标不可达"场景下测的。地形复杂、路径很长时，预算不足会让本来能找到的路变成
   截断路径——上线前必须在迷宫/多层地形上单独验一轮。

### 4.13 寻路收敛 + 脚本动作锁（2026-12-06，本轮改动）

**动机**：§4.8 压过一轮，但 mspt 仍有尖峰。读代码后发现：最大的 A\* 来源不是 `MeleeAttackGoal`，而是**我们自己**那些 `moveTo` 调用。

**三个根因**

1. **`isDone()` 的语义被误用**。`PathNavigation.isDone()` 只回答"我想不想要路径"，不回答"我现在能不能搜"——它在两种情况下都为 true：没有路径、以及刚走完最后一个节点。再加上很多地方先 `navigation.stop()`，于是 `if (isDone()) moveTo(...)` 等于**每 tick 一次全量 A\***。
2. **失败的搜索不返回 null**。`PathFinder` 给回的是 `canReach() == false` 的**部分路径**，走几步就走空 → 又触发一次搜索。目标在墙后/柱子顶时这是一条永久 A\* 流。
3. **`stop()` 拦不住别人搜**。`stop()` 只是清空 path → `MeleeAttackGoal.canContinueToUse()` 变 false、目标结束 → 它的 `canUse` 下一轮自己再搜一遍。所以"每 tick stop 一次"既付了搜索钱又没达到目的。

**改动**

| 文件 | 改动 |
|---|---|
| `ZombiePathfinding`（**新**） | 统一闸门。`claimAttempt(mob, intervalTicks)` 预约一次搜索（并写入下次允许时间，抖动取 `getId()*31 + tickCount/20`，把同 tick 生成的一伙僵尸拆开）；`noteResult` / `noteFailure` 对空路径与不可达路径做退避（调用点给 40 / 30 tick）；`clear()` 在拿到真路径后清账 |
| `DiscHorde` / `ZombieHearing` / `FallenSurvivorZombie` | 三处热点改成 `isDone() && claimAttempt(...)` → `createPath` → `noteResult` → `moveTo(path)`。唱片尸潮原本 `isDone() \|\| tickCount % 10 == 0` 就重搜，且一伙尸潮同 tick 生成 → 整齐的方波；逃生幸存者一轮最多 5 次搜索（4 个随机候选 + 兜底），现在整轮也过闸门，找不到还额外退避 |
| `ZombieActionLock`（**新**）+ `MeleeAttackGoalLockMixin`（**新**，第 10 个 mixin） | 脚本驱动阶段（攀爬 / 扒边 / 跑酷 / 告警停顿）改为在 `MeleeAttackGoal.canUse` 的 HEAD 直接 cancel，**拦在搜索之前**；`ClimbShared.hold()` 只阻尼移动、不碰导航。旧写法在 `ZombieClimbing` / `ZombieLedgeGrab` / `ZombieParkour` / `tickDetectionPause` 里每 tick 调 `stop()` |
| `ZombieStepUp` | `setBaseValue` → **可移除的 `AttributeModifier`**（`zombies_are_runners:easy_step_up`，`ADD_VALUE`，增量按当前 base 算）。原来直接改 base 会覆盖数据包/其他 mod 的设置，且开关关掉也不还原——"关掉 mod ≠ 原版僵尸"，性能对照的前提被破坏 |
| `ClownZombie` / `ClownMusicClient` | 小丑音乐从"只在状态切换时发包"改成**心跳租约**：服务端每次聚集扫描重发 playing，客户端 `HOLD_TICKS = 40` / `RELEASE_TICKS = 6`。修掉两个 bug：玩家在音乐开始后才走进范围收不到（主题永不播放）、两个小丑重叠时先停的那个把还在播的掐掉 |
| `ClownZombie` / `DiscHorde` / `JukeboxDiscs` / `ZombieStepUp` | 全部挂 `ENABLE_MOD` 门控，且带**自愈**：开关关掉后已在进行中的唱片尸潮自己 `unlure()`、音乐自己释放、`JukeboxDiscs` 的 session map 清空。否则"mod 关"这一相位测到的不是原版 |
| `ZombieHearing` | `HEARD` / `LAST_NOISE` 两个 UUID 缓存补生命周期：`EntityLeaveLevelEvent`、`PlayerLoggedOutEvent`、`ServerStarted` / `ServerStopping` 全部释放。否则僵尸死了/卸载了，`Heard` 记录会把 `Player` 对象一直钉住；`LAST_NOISE` 里的世界时间跨存档无意义 |
| `TargetGoalMemoryMixin` | 目标没变时不再重复 `setTarget`。NeoForge 的 `Mob#setTarget` 每次都会发 `LivingChangeTargetEvent`，而这里在每次 `canContinueToUse` 里都调一次 |
| `LivingEntityMixin` | 视线射线（0.05 步长）对同一个方块格去重（原来每格读 20 次），并改走 `StructureProbe.stateAt`——否则"能不能看穿"用世界读、攀爬/碰撞用子级读，同一块方块会得出相反结论 |

**验证状态**：只有 `build --offline` + `runServer` 到 `Done`（0 ERROR / 0 mixin 失败）。**手感没有实机验证**——尤其 `ZombieAggressivePathfinding` 新增的 `hasLivePath`（`ADVANCE_SAMPLE_TICKS = 10` / `ADVANCE_SQR = 0.09` 行进采样）：贴玻璃墙/栏杆绕路的僵尸以前每 `STOP_INTERVAL` 就被打断并强行转向障碍物，现在只要还在沿路径推进就交给原版。进游戏第一件事就是看这条。

**两个可复用的事实（2026-12-10 用 `javap` + NeoForm 源码核实，别再凭记忆推）**

- `MeleeAttackGoal.canUse()` 里 `createPath` 之前有 `lastCanUseCheck` 的 **20 tick 冷却**。所以来自这个 goal 的搜索上限是**每只每 20 tick 一次**——"每 tick 一次 A\*"只能来自别处，也就是我们自己的 `moveTo`。
- `net.minecraft.world.entity.ai.goal.ZombieAttackGoal` 只覆盖 `start/stop/tick`，**不覆盖 `canUse`** → 注入 `MeleeAttackGoal#canUse` 对所有僵尸（含尸壳、溺尸）都生效。

**残留（下次可以顺手做）**

- `ClownZombie` 的聚集扫描里那个 `moveTo` 还没过 `ZombiePathfinding` 闸门（已有 8 tick 节流 + `isDone()` 门控，风险低）。
- `ZombieSickness.tickDown` 仍每 tick 调 `ClimbShared.freeze()`（内含 `navigation.stop()`）。病躺时没有 target 所以不会真引发 A\*，只是无谓调用，可改 `hold()`。

### 4.14 寻路预算按"卡住"缩放（2026-12-10）

**来源**：§4.12 的实测结论一直没落地。`PathNavigation.setMaxVisitedNodesMultiplier(0.686)` 把 560 节点预算压到 384，
实测**每次搜索的方块查询 −5.9%、tick CPU −7.4%**，而且不动 `FOLLOW_RANGE`（不会缩短 64 格长记忆）。

**`canReach()` 不能当触发器（本次实测推翻的假设）**

在"玩家站在 5 格柱顶、12 只僵尸围住"的场地上实测 `getPath()` 分布：

```
t=100..300  reachable=4..6   partial=0   noPath=6..8
t=400..1100 reachable=3      partial=0   noPath=9      ← 冻结（见 §8 第 17 条）
```

**一只僵尸都没拿到"部分路径"**——主要失败形态是 `createPath` 直接返回 `null`。所以沿用 §4.13 那句
"失败的搜索不返回 null，而是 `canReach()==false` 的部分路径"去做判据，在这里**一次都不会触发**。
（第二个坑：被预算截断的长路径同样报 `canReach()==false`，拿它当判据会给"只是路远"的僵尸降预算，
越截断越容易再截断。）

**实现（`PathBudget`）**

| 项 | 做法 |
|---|---|
| 判据 | **到目标的距离是否在缩小**。每 4 tick 采样，`CLOSING_SQR = 0.1²`。这是"卡住"的地面真值：挤在人群里被推来推去不缩小距离，长而可走的路会缩小 |
| 触发 | 连续 `pathBudgetStallTicks`（默认 60 = 3 秒）没缩小 → `setMaxVisitedNodesMultiplier(0.686)` |
| 恢复 | 一旦开始缩小、或进入脚本驱动相位 → `resetMaxVisitedNodesMultiplier()` |
| 豁免 | 爬 / 扒边 / 跑酷 / 爬行 / 人泳 / 病躺。**`ZombieSqueeze.isDuck` 故意不在豁免里** —— 人群挤压既不驱动位移也不阻止寻路，把它列进去等于把最该抓的人群排除掉（实测撞出来的） |
| 挂点 | `tickChase` 第一行（每 tick 两次字段读）；`returnToCalm` 里释放 |

配置 `pathing` 段：`enablePathBudgetScaling`(true) / `pathBudgetMultiplier`(0.686) / `pathBudgetStallTicks`(60) / `debugPathBudget`(false)。

**验证状态**

- ✅ `build --offline` 通过；`runServer` → `Done (0.524s)`，0 ERROR；配置读回生效（`cfg=true`）；`debugPathBudget=false` 时 0 条日志。
- ❌ **触发器没有被验证**。三版探针（`canReach` 版 / 位移版 / 距离版）在同一场地里都是 `engage=0`，且上面那张表的计数在 t≈300~400 之后**完全冻结**。配合 §4.13 那次直接测到的 `EntityTickEvent.Post` 对僵尸停止投递（`tickEntries` 1785 → 0），结论是**探针造的这批僵尸跑到中途后不再 tick**，挂在 `tickChase` 上的 `update()` 自然不会执行。**这是测量环境的问题，不是这段代码的证据**（见 §8 第 17 条）。
- 所以：上线前请在真实存档里开 `debugPathBudget=true` 跑一轮，确认 `engage` 只出现在真正卡住的僵尸身上、并且卡住几秒后能自己 `release`。默认开着的理由是**最坏情况也只是"本来就寻不到路的僵尸拿到更小的预算"**，而不满意时一个配置键就能回到原样。

### 4.15 共享流场寻路（2026-12-11 并入 main，**默认关闭**）

整份设计/API 事实/踩坑在 **`FLOWFIELD.md`**，这里只记它和 main 的关系：

- 分支 `test/flow-field-pathfinding` 已并入 main（合并提交 `c8f5543`），配置键在 `flowfield` 段，`enableFlowField=**false**`。
- 它替换的是 §4.13 那条"每次派发一次 A\*"的路径：一次从玩家出发的 Dijkstra（`WalkNodeEvaluator` 扩展、成本照抄 `PathFinder`），所有追击僵尸从同一张距离场里读路线，成本对僵尸数**无关**。
- **未被验证的核心问题**：A/B 没有测出来。原因是 §8 第 17 条那个"探针僵尸中途停止 tick"，不是代码本身。
- 和 §4.14 的关系：两者互不冲突，但**不要同时开**——流场接管寻路时不产生 A\*，预算缩放自然无事可做；反过来预算缩放开着也不影响流场。上线验证时建议一次只开一个，否则读数无法归因。

---

## 5. 配置

文件：`config/zombies_are_runners-common.toml`（`ModContainer#registerConfig(COMMON, …)`）。

开关（默认值见括号）：

**总开关** `enableMod`(true) · `enableChasing`(true)

**移动能力** `enableClimbing`(true) · `enableLedgeGrab`(true) · `enableEasyStepUp`(true) · `enableParkour`(true) · `enableCrawlThroughGaps`(true) · `enableHuskCrawl`(true) · `enableHearing`(true) · `enableHumanSwimming`(**false**) · `enableStructureSupport`(true，Sable 集成)

**战斗/破坏** `enableMeleeAttacks`(true) · `enableGlassBreaking`(true) · `enableDoorBreaking`(true) · `enableBurningPanic`(true) · `enableAggressivePathfinding`(true) · `enableVanillaRangedWeapons`(**false**) · `enableMegaAlert`(true)

**内容** `enableRiotZombie` `enableJimmyGibbsJunior` `enableCedaZombie` `enableClownZombie` `enableWorkerZombie` `enableFallenSurvivor` `enableSickZombies`(+`enableSickLieDown` / `enableSickWallLean` / `enableSickVomit` / `enableSickSit`) `enableZombieFights` `enableDiscLoot` `enableHordeMusic` `enableBeatenMusic` `enableEnhancedAnimations` `enableLongMemory` `clearSpawnWeapons`

**列表** `zombieBehaviorEntities` / `huskBehaviorEntities`（哪些实体套用僵尸行为）

**数值**（`hearing` 段）`breakRadius` 24 / `placeRadius` 18 / `runRadius` 12 / `runIntervalTicks` 10 / `lockOnRadius` 12 / `investigateSeconds` 8

**数值**（`pathing` 段）`enablePathBudgetScaling` true · `pathBudgetMultiplier` 0.686 · `pathBudgetStallTicks` 60 · `debugPathBudget` false（见 §4.14）

**开关**（`flowfield` 段，默认全关/默认值）`enableFlowField` **false** · `flowFieldRadius` 32 · `flowFieldMaxNodes` 12000 · `flowFieldMinRebuildTicks` 4 · `flowFieldRescanTicks` 20 · `debugFlowField` false（见 §4.15 与 `FLOWFIELD.md`）

> 改 `gradle.properties` 的 `mod_version` 后**必须 clean 或 `processResources --rerun-tasks`**，否则 jar 内 `neoforge.mods.toml` 仍是旧版本号（Gradle 不把 gradle.properties 当 processResources 的输入）。这个坑在别的项目上踩过。

---

## 6. 怎么开发 / 验证

### 构建

```powershell
# 通过 mc_gradle（项目内一律走这个，不要直接调 gradlew）
mc_gradle { projectDir: "D:\C\MC\mods\projects\zombies-are-runners", task: "build", args: ["--offline","-q"] }
```

### 开发服务器

```
run/eula.txt 已是 eula=true
mc_launch { root: "...\zombies-are-runners", taskPath: "runServer", wait: "ready" }
mc_launch_logs / mc_launch_stop
```

**重启前务必确认端口 25565 真的空了**。`mc_launch_stop` 有时显示 stopped 但 java 进程还握着端口，下一个实例就 `BindException: Address already in use` 然后整个启动崩在 `Failed to initialize server`。清端口：

```powershell
Get-NetTCPConnection -LocalPort 25565 -State Listen   # 找到 OwningProcess
# 确认命令行含 zombies-are-runners 再 Stop-Process
```

### 验证方法（本项目的标准做法）

**没有单元测试**。所有功能验证都是「临时探针 + 真机 runServer + 删探针」：

1. 写一个 `@EventBusSubscriber` 探针类，在 `ServerStartedEvent` 里搭测试地形 / 生成实体，在 `ServerTickEvent.Post` 里打日志；
2. `mc_gradle build` → `mc_launch runServer` → 读日志；
3. **验证通过后删掉探针类，重新 build**，再核验 jar 里没有 `*Probe*.class`。

两个必须遵守的测试前提：

- **白天测僵尸会误判**：僵尸在阳光下着火 → `tickBurning` 先清目标进恐慌，看起来像"功能没生效"。测前 `level.setDayTime(18000L)` 或给僵尸戴头盔。
- **旧存档会干扰**：残留僵尸/实体影响判断，测前 `Remove-Item run\world -Recurse -Force`。

需要"玩家"时用 `FakePlayerFactory.getMinecraft(level)`（`isSpectator`/`isCreative` 都是 false，`huntable` 通过）。

---

## 7. 现状与已知问题

### 已验证

- 构建：`--offline` 冷构建 15 s，`BUILD SUCCESSFUL`。
- 循声：近距锁定保持 + 中距自主接近，见 §4.1。
- 爬行钻低洞：碰撞箱 `1.95 → 1.00 → 1.50 → 1.95`，`getDimensions(STANDING)` 同步，见 §4.2。
- 步高：`before=0.6 after=1.125`。
- **病僵尸待机动画（2026-12-03）**：服务端病发可存活整段（最长 2741 tick）、客户端读到同值、客户端碰撞箱躺 `0.50` 坐 `1.00`、截图可见躺姿与呕吐粒子，见 §4.7。
- **最终产物装载（2026-12-03 性能第二轮后）**：`clean build --offline` 通过（`zombies_are_runners-1.7.0.jar`，26.4 MB，sha256 `8FDD6C0A…96BF4`），`runServer` 启动到 `Done (1.144s)`，日志 0 ERROR / 0 异常 / 0 mixin 失败。
- **MSPT（2026-12-03）**：60 只僵尸锁柱子顶假玩家，mean 9.34 → **6.24 ms**，p95 14.93 → **8.41**，max 23.66 → **13.73**，见 §4.8。第二轮见 §4.9：小丑扫描 ABBA 差值 +0.78 → **+0.06 ms**；mod 真实占比用同轮 `P`(开) vs `M`(关) 量，参考值 14.04 vs 9.20 ms。
- 无 Sable 时方块探测与 vanilla 等价（9 项探针 0 差异，历史记录在 PORTING.md §10）。
- 有 Sable 2.0.6 时走完整路径无 `NoClassDefFoundError`。
- 产物干净：jar 内 0 个 `dev/ryanhcode/*`、0 个探针类（只有 `StructureProbe` 与 `StructureProbe$Cache`——那是正经的方块探测层，不是临时探针）。
- **接手复验（2026-12-10）**：`mc_gradle build --offline -q` 通过（68 条 `EventBusSubscriber.bus()` removal 警告，无害）；`runServer` → `Done (4.923s)`，0 ERROR / 0 异常，10 个 mixin 全部应用（`Compatibility level JAVA_21`、MixinExtras 0.5.3）。**§4.13 那轮改动只做了构建 + 装载验证，手感完全没验**。

### 未验证 / 已知限制（重要）

| 项 | 状态 |
|---|---|
| **转圈是否消失** | 已按因果修复（朝向锁），**没有实机复现环境**，需要你在有物理结构的存档里确认 |
| **攀爬命中率** | 同上，斜向探针是逻辑补强，未统计命中率 |
| **贴地结构旁的行为** | 探针策略已改，未实机确认"隔空卡住"是否消失 |
| **爬行 / 蹲伏的 `amount()` 在服务端恒为 0**（2026-12-03 修，仅构建+装载验证） | `HuskCrawl.amount()` / `ZombieSqueeze.amount()` / `ZombieSqueeze.duckAmount()` 读的 `prev/curr` 对**只有客户端 tick 在维护**（`ClientLevel#tickNonPassenger` 也发 `EntityTickEvent.Post`，客户端从同步的 `CRAWL_TICKS`/`PRONE_TICKS`/`DUCK_TICKS` 重算 prev/curr）。所以**客户端渲染一直是好的**；坏的是服务端那条：`ZombieSickness.canBeSick` 里的 `HuskCrawl.amount(z, 0) < 0.001` 永远成立 → "爬行中不发病"的守卫形同虚设。已改为服务端直接读原始计数（客户端分支一字未动） |
| 真实结构上的攀爬实走 | 没在正版 Sable 结构上完整走一遍爬墙流程 |
| 旋转/倾斜结构 | 世界整数网格 vs 子级局部网格不对齐 → 多表现为"不爬"而不是崩溃；`canOccupy` 在旋转结构上偏保守（会误判为堵） |
| 结构上的破玻璃 | 未做（要用 Sable 自己的方块移除路径，不是 `level.destroyBlock`） |
| 爬行时攻击 | 低姿态下近战判定未专门调整 |

---

## 8. 踩坑速查（省下重新考古的时间）

1. **尺寸 mixin 必须挂 `LivingEntity`**：`LivingEntity#getDimensions` 是 `final` 且重写 `Entity`，挂 `Entity` 的注入对生物永不执行，且不报错。同理任何"父类声明的 final 方法"都要先确认声明在哪个类。
2. **`neoforge.mods.toml` 依赖字段是 `type`**（`required`/`optional`/`incompatible`/`discouraged`）。`mandatory=false` 会被静默忽略并落回 REQUIRED → 可选依赖变硬依赖，没装 Sable 在 pre-load 就 FATAL。`ordering="AFTER"` 和 `side` 仍有效。
3. **手动 `setTarget` 遇到 `mustSee=true` 的目标AI会一 tick 就被清掉**，要每 tick 重申（见 §4.1）。
4. **导航目标别用玩家脚的 Y**：`moveTo(x, 玩家Y, z)` 在玩家站方块上/悬空时经常直接寻路失败，僵尸原地杵。用僵尸自己的 Y。
5. **1.21.1 没有 `SynchedEntityData#define` hack 的活路**，用 `ZombiePursuitData` 的同步附件 + `ZombieChannel`。
6. **1.21.1 没有 `SynchedEntityData` 的 `LivingEntity#getDimensions` 注入面**（同上），也没有 `getStandingEyeHeight` / `Entity#getEyeHeight(Pose, EntityDimensions)`（已删）。
7. **`bus = EventBusSubscriber.Bus.GAME` 已过时**（64 条警告），但删了行为会变（默认 bus 规则不同），暂时保留显式写法。
8. **Gradle 增量编译对删除的源文件**：删类后一定要 `build` 并核验 jar 内容，`build/classes` 里可能残留旧 class。
9. **离线构建依赖全局 NeoForm 缓存**：换机器要预先让 `maven.neoforged.net` 可达，或把缓存搬过去。
10. **`ZombieChannel` 的 key 就是身份，必须全 mod 唯一**：1.20.1 的 `defineId` 靠自增 id 区分，同名字段互不影响；移植按名字塞进同一个 `CompoundTag`，重名 = 两个系统共用一个槽位、互相覆盖，而且**不报错**。§4.7 的病僵尸动画全灭就是这么来的（`ZombieSickness.DATA` vs `ClimbAnim.DATA`）。现在 `ZombieChannel` 撞车会打 ERROR。
11. **`STATE` 只序列化、不同步**：客户端读 `ZombiePursuitData.of(z)` 拿到的是**客户端自己那份**。想让它两边都有值，就得在客户端的 `EntityTickEvent.Post` 里从同步通道重算一遍——`HuskCrawl` / `ZombieSqueeze` 的 `prev/curr` 就是这么做的（顺便：这也意味着**别在服务端读这些 prev/curr**，服务端没人维护它们；要读就读原始计数）。判断一行代码在哪一侧跑，先看它有没有 `level().isClientSide()` 分支。
12. **`--quickPlaySingleplayer <名字>` 是客户端探针的最短路径**：`build.gradle` 的 `runs.client` 里加（`programArgument` 一次只吃一个参数，名字带空格也能整体传）。配合"进服后把玩家切成 spectator + 就地搭测试箱"，就能在不点 UI 的情况下跑完整的服务端→客户端链路。
13. **不要在每 tick 的代码里调 `PathNavigation.stop()`**：`stop()` 清空 path → `MeleeAttackGoal` 结束 → 下一 tick 重新 `moveTo()` → **整条 A\***。目标不可达时这条 A\* 会跑满节点预算还失败，"每 tick 一次全量寻路 × 几十只僵尸"就是 MSPT 尖峰的来源（§4.8）。要打断寻路就按 tick 节流。
14. **`(tickCount & 1) == 0` 这类节流在大群里等于同步突发**：同 tick 生成的一伙僵尸 tickCount 相同，全部落在同一批 tick 上扫描。用 `(tickCount + entity.getId())` 把相位打散，峰值立刻摊开。
15. **测 MSPT 的正确姿势**：临时探针 + `FakePlayer` + 在**运行期**用 `ModConfigSpec.BooleanValue#set` 逐项关模块，`ServerTickEvent.Pre→Post` 量墙钟。比 JFR 快得多——JFR 会被 `setBlockAndUpdate` 搭场地时的区块生成噪声淹没（实测 worldgen 占 13% 采样），还得按时间戳切窗口。
16. **别把 jar 的 sha256 当指纹记进文档**：本工程 `build.gradle` 的 `jar { manifest { ... "Implementation-Timestamp": new Date() ... } }` 让每次构建的 jar 都不相同（哈希变、体积甚至会差 1 字节）。同一个源码树连 build 两次就是两个哈希——所以文档里只能写"哪一次构建的哈希"，验产物请核 **内容**（`entries` 数、mixin 清单、`META-INF/neoforge.mods.toml` 里的 `version`）而不是整包哈希。

17. **探针里"僵尸不动了"先怀疑探针本身**：在 `ServerStartedEvent` 里用 `EntityType.create` + `addFreshEntity` 造的僵尸，跑到 t≈300~400 之后会**整体停止 tick**。现象是：`EntityTickEvent.Post` 的入口计数器归零、`getNavigation().getPath()` 返回的对象不再更换、`getPath()` 统计完全冻结，但实体仍然存在、`getEntitiesOfClass` 仍能查到、同期 `ServerTickEvent.Post` 一切正常。三版不同设计的探针全部复现，机制**未定位**。后果：**所有挂在实体 tick 上的功能（§4.13 的流场、§4.14 的预算缩放）都没法用这种探针验证**——要么用真实玩家进服，要么先解决这个冻结。反过来，读这类探针的日志时，看到"数字不变"要先想到这条，而不是先改被测代码。

18. **`PathNavigation.createPath` 有 12 个重载**：想用 mixin 数"发生了多少次寻路"，`method = "createPath"` 只会命中其中一个（实测只数到 3~7 次，而同期方块查询是几千/tick）。要么写完整描述符，要么换计数器（`PathNavigationRegion#getBlockState` 是好用的那个）。

更多历史细节见 `PORTING.md`（§1–§13，含 Sable 子级方块的坐标系、爬行 mixin、循声、转圈，以及每条的验证输出）。

---

## 9. 下一步建议（按性价比排序）

1. **实机确认 §7 那三项未验证的修复**（转圈 / 攀爬命中率 / 贴地结构）。这是唯一阻塞"可以发版"的事。
2. **实机确认 §4.8 的节流没有毁手感**：`push` 现在每 10 tick 才断一次寻路，重点看"撞墙后有没有迟疑/绕路"。
3. 攀爬命中率如果能稳定复现"该爬不爬"，下一步不是再加方向，而是**把攀爬列的计算搬到子级局部坐标系**（`StructureProbe` 已有 pose 变换，缺的是 `localBlockPos()` 这层封装）。
4. 旋转结构上的 `canOccupy` 偏保守 → 如果实际影响大，可以改成"Sable 自己算过的碰撞盒"而不是世界 AABB 转局部。
5. 结构上的破玻璃：接 Sable 的方块移除路径。
6. 剩下的大头是**每 tick 每僵尸好几处 `CompoundTag` 读**（各模块的 `isBusy/isFrozen/isClimbing` 都在 NBT 里查 key）。要再降 mspt，得把这些热点状态提到实体字段或打包进一个 long，属于结构性重构，收益约 1 ms/60 只。
7. 补一点最小自动化：给 `HuskCrawl.shouldCrawlThroughGap`、`ClimbShared` 朝向锁这类纯逻辑加 GameTest 或直接 JUnit（不依赖世界的那部分），能省掉不少探针往返。

---

## 10. 相关文件索引

| 文件 | 内容 |
|---|---|
| `README.md` | 玩家向：功能表、配置、兼容性 |
| `PORTING.md` | 移植技术笔记 §0–§13，所有踩坑与验证输出 |
| `HANDOVER.md` | 本文件 |
| `D:\C\MC\mods\reports\sable-step-height-boundary-20261202.md` | Sable 抬脚探测边界条件分析（可给别的项目复用） |
| `D:\C\MC\mods\dist\` | 发布产物 |
| `D:\C\MC\mods\_port\` | 反编译/移植脚本（tsrg 映射、标识符替换等） |
| `D:\C\MC\mods\_sable_dec\` | Sable 反编译源码（753 个 java 文件）+ companion 源码 |
