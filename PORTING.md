# 移植手账：Forge 1.20.1 → NeoForge 1.21.1

对象：`zombies_are_runners-1.7.0.jar`（Forge 47.x / MC 1.20.1，modId `zombies_are_runners`，资源命名空间 `zombie_pursuit`）。
产线：`_port/` 下的反编译源码 → 逐类迁移 → 本工程。

## 0. 拿到可读源码（上游没有开源仓库）

1. 拆 jar：`com/example/zombiepursuit` 共 **74 个类 / 10,302 行**。
2. 生产 jar 的**类名是官方名，方法名是 SRG**（`m_6084_` 这种）。做法是把两份映射**按描述符精确 join**：
   - `mcp_config-1.20.1.zip` 的 `config/joined.tsrg`（`tsrg2`：obf 名 + SRG 名 + 数字 id）
   - Mojang 官方 `client_mappings` / `server_mappings`（官方名 ↔ obf 名）
   - 合成 `m_\d+_ / f_\d+_ → 官方名` 表，覆盖率 **494/494 个 id，0 冲突**。
3. Vineflower 1.10.1 反编译，再按表做标识符替换 → 可读源码。
   脚本留在 `_port/`：`mkmap.py`、`apply_map.py`、`transform.py`、`fix*.py`。

> 关键坑：mojmap 的字段签名带泛型（`EntityType<Zombie> ZOMBIE`），join 前必须剥掉 `<>`，
> 否则整类字段丢失；另外 `->` 里的 `>` 会把括号计数带偏。

## 1. Forge → NeoForge（平台层，纯改名）

| 1.20.1 | 1.21.1 |
|---|---|
| `net.minecraftforge.eventbus.api.*` | `net.neoforged.bus.api.*` |
| `net.minecraftforge.fml.common.Mod.EventBusSubscriber(bus = Bus.FORGE)` | `net.neoforged.fml.common.EventBusSubscriber(bus = Bus.GAME)` |
| `ForgeConfigSpec` | `net.neoforged.neoforge.common.ModConfigSpec` |
| `ForgeRegistries.ITEMS/MOB_EFFECTS/ENTITY_TYPES` | `BuiltInRegistries.ITEM/MOB_EFFECT/ENTITY_TYPE`（`getValue` → `get`） |
| `RegistryObject<T>` | `DeferredHolder` / `DeferredItem<T>` / `Supplier<T>` |
| `FMLJavaModLoadingContext.get().getModEventBus()` | `@Mod` 构造器注入 `IEventBus` |
| `ModLoadingContext.get().registerConfig(...)` | `ModContainer#registerConfig(...)` |
| `EventHooks.onFinalizeSpawn(mob, level, diff, type, data, tag)` | `mob.finalizeSpawn(level, diff, type, data)`（事件由 `Mob#finalizeSpawn` 内部触发） |
| `SimpleChannel` + `registerMessage(id,…)` | `RegisterPayloadHandlersEvent` → `PayloadRegistrar.playToClient(type, StreamCodec, handler)` |
| `PacketDistributor.PLAYER.with(() -> p)` + `CHANNEL.send` | `PacketDistributor.sendToPlayer(p, payload)` |
| `DistExecutor.unsafeRunWhenOn(Dist.CLIENT, …)` | 客户端钩子字段（见 §3），1.21 已无 `DistExecutor` |

事件类改名/拆分：`LivingHurtEvent` → `LivingDamageEvent.Pre`（`setCanceled/setAmount` → `setNewDamage`）；
`LivingAttackEvent` → `LivingIncomingDamageEvent`；`LivingEvent.LivingTickEvent` → `EntityTickEvent.Post`；
`TickEvent.PlayerTickEvent/LevelTickEvent` → `event.tick.PlayerTickEvent.Post` / `LevelTickEvent.Post`（没有 `phase` 了）；
`MobSpawnEvent.FinalizeSpawn` → `FinalizeSpawnEvent`；GUI overlay 全套换成 GUI layer
（`RegisterGuiOverlaysEvent` → `RegisterGuiLayersEvent`，`VanillaGuiOverlay.VIGNETTE` 不存在 → `registerAboveAll`）。

## 2. 原版 API 变化（1.20.1 → 1.21.1）

- `new ResourceLocation(a, b)` → `ResourceLocation.fromNamespaceAndPath(a, b)`；单参 → `ResourceLocation.parse(s)`。
- `Entity#isAddedToWorld()` → `isAddedToLevel()`；`setMaxUpStep(f)` 删除 → `Attributes.STEP_HEIGHT` 属性。
- `Entity#getPersistentData()` 删除（见 §3）。
- `MobType` 整个枚举删除 → `mob.getType().is(EntityTypeTags.UNDEAD)`。
- `AttributeModifier` 变成 record：`(ResourceLocation id, double amount, Operation)`；`Operation.ADDITION/MULTIPLY_TOTAL`
  → `ADD_VALUE / ADD_MULTIPLIED_TOTAL`；`getAmount()` → `amount()`；`AttributeInstance#getModifier(ResourceLocation)`。
- `LivingEntity#hasEffect(MobEffect)` → `hasEffect(Holder<MobEffect>)`（`Holder.direct(...)`）。
- `EntityDimensions.height/width` 字段 → record 访问器 `height()/width()`。
- `GoalSelector#getRunningGoals()` 删除 → `getAvailableGoals().stream().filter(WrappedGoal::isRunning)`。
- `Arrow(Level, LivingEntity)` → `new Arrow(EntityType.ARROW, level)` + `setOwner`；`setSecondsOnFire` → `igniteForSeconds`。
- `CrossbowItem.setCharged(stack, bool)` → `DataComponents.CHARGED_PROJECTILES` 组件。
- `GlassBlock` / `AbstractGlassBlock` 删除 → 统一用 `BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("glass")`。
- 渲染：`BufferBuilder.begin()/vertex()/endVertex()/end()` → `Tesselator#begin`、`VertexConsumer#addVertex/setUv/setColor/setLight`、`buildOrThrow()`；
  `ParticleRenderType` 变成 `BufferBuilder begin(Tesselator, TextureManager)` 的接口；
  `Model#renderToBuffer` 去掉颜色参数，`ModelPart#render` 用 `int` ARGB 颜色；
  `LivingEntityRenderer#setupRotations` 多一个 `float scale` 参数；
  `RenderLayer#coloredCutoutModelCopyLayerRender` 变成 6 个 float + `int color`；
  `EntityRenderersEvent.AddLayers#getSkins()` 返回 `PlayerSkin.Model` 而非 `String`。

## 3. 三个“必须换做法”的地方

### 3.1 每实体状态：`getPersistentData()` → 数据附件

1.20.1 的 `CompoundTag state = zombie.getPersistentData()`（113 处）在 NeoForge 1.21.1 不存在。移植用
`AttachmentType<CompoundTag>`（`ZombiePursuitData.STATE`，随实体序列化）承载**原封不动的 NBT 键**，
所有调用点只是把 `x.getPersistentData()` 换成 `ZombiePursuitData.of(x)` —— 行为逻辑一行没改。

### 3.2 同步字段：`SynchedEntityData#define` 反射 hack → `ZombieChannel`

原作往原版僵尸身上塞了 **15 个** 运行时定义的 synched data（`CEDA_DATA`、`CRAWL_TICKS`、`CHASING_DATA`…），
靠调用私有 `SynchedEntityData#define` 实现（1.20.1 的映射缺口）。1.21.1 没有这条路，改为：

- `ZombieChannel<T>`（等价 `EntityDataAccessor`）：`ZombieChannel.flag("ceda")` / `.counter("crawl_ticks")`；
- `ZombiePursuitData.SYNCED`：**既序列化又同步**的附件（`serialize(CompoundTag.CODEC).sync(ByteBufCodecs.COMPOUND_TAG)`）；
- `ZombiePursuitData.synced(entity)` 返回 `Sync` 门面，方法名保持 `hasItem/define/get/set`，
  于是 `SynchedEntityData data = zombie.getEntityData();` 只是变成 `ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);`。

客户端读这些值（渲染器、姿势、动画）无需额外包——附件同步会跟着实体一起下发。

### 3.3 唱片：`RecordItem` → `JukeboxSong` 数据包

1.21 删了 `RecordItem`。现在「唱片」= 普通 `Item` + `DataComponents.JUKEBOX_PLAYABLE` 组件，
指向 `JukeboxSong` 注册项，而注册项由**数据包 JSON** 定义：

```
data/zombie_pursuit/jukebox_song/{re_your_brains,midnight_ride,one_bad_man}.json
  { comparator_output, description(translate=原 lang 的 .desc 键), length_in_seconds, sound_event }
```

`ZombiePursuitItems.lengthOf(item)` 仍按 tick 返回时长，供 `JukeboxDiscs` 的尸潮/火花判定使用，
所以 JSON 里的 `length_in_seconds` 必须和代码常量同步（5652/3821/3642 tick ÷ 20）。

## 4. Mixin

1.21.1 运行时就是官方名，**不需要 refmap** —— 删掉 `refmap` 行即可，`method = "…"` 里的官方名原样可用。

必须改的注入点（`Entity#getEyeHeight(Pose, EntityDimensions)` 在 1.21 没了，`getEyeHeight(Pose)`/`getEyeHeight()` 变 final 且走缓存）：

> ⚠️ **本节关于 `getDimensions` 的结论已被 §12 推翻**：`LivingEntity#getDimensions(Pose)` 是 `final` **且重写了** `Entity` 的同名方法，挂在 `Entity` 上的注入对任何生物**一次都不会执行**。尺寸逻辑现在统一在 `LivingEntityDimensionsMixin`（一条五级姿势优先级链），下表那三条 mixin 只保留 `getEyeY` / `getEyeHeight`。读本节时以 §12 为准。

| Mixin | 处理 |
|---|---|
| `ZombieSwimEyeHeightMixin` | 去掉 2 参 `getEyeHeight` 注入；游泳判定用的 `getDimensions(Pose)` 挪到这里（Entity 上） |
| `HuskCrawlMixin` / `SickLieMixin` | 同样去掉 2 参注入 |
| `ZombieSwimStateMixin` | `LivingEntity` 不再重写 `getDimensions`、且 `getStandingEyeHeight` 不存在 → 删掉这两个注入，保留 `isVisuallySwimming` / `getSwimAmount` |
| `BreakDoorGoalMixin` | 目标签名已是 `isValidDifficulty(Difficulty)`，不变 |
| `LivingEntityMixin` / `TargetGoalMemoryMixin` / `ZombieDrownedConversionMixin` | 目标仍在，不变 |

`(Entity) this` 这类自转在 Mixin 里不合法，统一改成 `(Entity)(Object) this`。

## 5. 光影：丢掉 post chain

原 jar 带 `shaders/post/zombie_vision{,_rage}.json`，1.20.1 用 `GameRenderer#loadEffect` 挂上。
1.21 的 post 链格式、`PostChainConfig`、`Minecraft#getShaderManager` 全换了一代；而这套链**只做了一次恒定
颜色卷积**（`color_convolve`：Saturation 0.85 / ColorScale 1.25,0.82,0.5），等价于一层固定色调。

所以：`ZombieVisionOverlay` 保留全部节奏逻辑（心跳 `beat`、血管贴图缩放、追逐时的降饱和），
红色的 `triangle fan` 换成 `GuiGraphics#fill`（原调用中心色==边缘色，本就是纯色叠层）；
`ZombieVisionFilter`（维护 post chain 生命周期的类）整个删除。视觉结果一致，少一条 GPU 通道。

## 6. 验证记录

- `gradlew build`：**BUILD SUCCESSFUL**，产物 `zombies_are_runners-1.7.0.jar`（26,983 KB / 364 entries）。
- `runServer`（专用服务器）：模组加载 → 配置读取无 warning → 混入全部应用 → 世界生成 → `Done (3.2s)`；
  临时冒烟测试在出生点生成 40 只混合僵尸（普通/Husk/Drowned）跑 ~900 tick：**0 exception、0 ERROR**（冒烟类已删）。
- `runClient`：资源包 `mod/zombies_are_runners` 正常加载，OpenAL/贴图图集正常，进世界 `Dev joined the game`，
  **0 exception**。（`zombie_attack/step_walk/step_run` 的 `Missing sound` 警告原版 1.20.1 同样存在——那三个事件原本就没配音频。）

## 7. 还没做 / 可以继续的

- 构建时有 **64 条 `EventBusSubscriber.bus()` 已过时** 的警告（保留 `bus` 是刻意的：21.1 起总线按事件类型自动路由，
  但显式写 `bus = GAME/MOD` 在 21.1.249 上行为确定、已验证；等真升 21.2+ 再统一删）。
- 自定义尸潮音乐与小丑音乐用的是 `AbstractTickableSoundInstance`，1.21.1 行为一致，但没有在游戏内实际听过——需要你实机确认音量/淡出。
- `TargetFocusLayer` 会给**所有** HeadedModel 的活体渲染器加图层（原作者如此），开销随实体类型数增长；觉得重可以改成只加给三个僵尸渲染器。
- 唱片 JSON 的 `length_in_seconds` 与代码常量是两处真相，改时长要同时动。
- `ZombiePursuitData.Sync#set` 加了「值没变就不写附件」的短路，否则 `tickChase` 每 tick 写一次追逐标记会变成
  每只僵尸每 tick 一个同步包（40 只僵尸 ≈ 800 包/秒）。以后再加 channel 记得走同一个门面。

## 8. 方块判定改成标签（2026-12-01，后续改动）

原作把“能爬的东西”写死成 `block instanceof FenceBlock || WallBlock || IronBarsBlock`，模组的栅栏/墙/栏杆
一律不认。现在改成数据驱动的三个标签（`ZombiePursuitTags`）：

| 标签 | 谁在用 | 默认值 |
|---|---|---|
| `zombies_are_runners:climbable` | `ClimbShared` / `ZombieClimbing` / `ZombieLedgeGrab` / `ZombieReach` / `ZombieAggressivePathfinding` | `#minecraft:fences` `#c:fences` `#minecraft:walls` `#minecraft:climbable` `minecraft:iron_bars` |
| `zombies_are_runners:see_through` | `LivingEntityMixin#isTransparentForMobVision`（视线） | 栅栏 + 栅栏门 + 铁栏杆 + `#c:glass_blocks` `#c:glass_panes` |
| `zombies_are_runners:reach_through` | `ZombieReach#isSeeThrough`（隔着打人） | 铁栏杆 + 玻璃块/玻璃板 |

另有两处顺带改掉：

1. `ClimbShared#collisionTop` 原来写死 `铁栏杆 ? 1.0 : 1.5`，现在读 `state.getCollisionShape(level, pos).max(Y)`，
   删掉了魔数，模组方块自定义形状也能算对（签名因此多带 `Level` + `BlockPos`）。
2. `ZombieReach` 里那段没人调用的 `KEYWORDS` / `nameLooksTransparent` 死代码，整合进 `ZombiePursuitTags`
   作为“没打标签的方块”的兜底（`glass/window/pane/bars/grate/grill/mesh/cage/lattice`）。
   `ZombiePursuitEvents#isGlass` 也改走 `isGlass`：先查 `c:glass_blocks` / `c:glass_panes`，再查名字。

标签解析实测（临时探针跑一次服务端，已删）：`climbable` 47 项、`see_through` 59 项、`reach_through` 36 项；
`oak_fence / cobblestone_wall / iron_bars / ladder` 判定为可爬、`oak_fence_gate` 不可爬（与改前一致，梯子是新增能力）；
`glass / bars / fence` 透视 `true`、`stone` `false`。

注意：`#minecraft:climbable` 把梯子、藤蔓、脚手架也算进来了（用户要求“梯子”）。不想要就把那行从
`climbable.json` 删掉，或用数据包覆盖整个标签。

## 9. 与 Sable 物理结构的台阶兼容（2026-12-02）

**现象**：僵尸在普通地形能直接走上 1 格台阶，但站在 Sable 的子级（物理结构）上、或从世界迈上结构时，
会被 1 格高的方块卡住。改成标签判定前后都存在，与标签无关。

**根因**（读 sable-neoforge 2.0.6 `dev.ryanhcode.sable.sublevel.entity_collision.SubLevelEntityCollision#tryStepUp`）：

```java
entityBoundsOBB.getDimensions().set(xsize, ysize, zsize).add(0.1, 0.1, 0.1);   // 全尺寸 +0.1 ⇒ 每边 +0.05
for (currentStepUp = 0.0; currentStepUp <= maxStepHeight; currentStepUp += 0.0625) {
    ...
    if (!hasCollision(...)) { freeCount++; break; }
}
```

探测循环的最高采样点就是 `maxUpStep` 本身。步高恰为 1.0 时最高只测到 1.0，而放大后的包围盒底边在
`1.0 - 0.05 = 0.95`，仍然压着台阶顶面 → 永远找不到空位 → 抬脚判定失败。0.5 格台阶没事，因为
`0.6` 的步高能测到 `0.5625`，比 0.5 高。

`tryStepUp` 的算术复现（`_port/sable_step_check.py`）：

| maxUpStep | 1 格台阶 | 0.5 格台阶 |
|---|---|---|
| 0.6（原版） | FAIL | ok @ 0.5625 |
| **1.0（改前）** | **FAIL** | ok @ 0.5625 |
| 1.0625 | ok @ 1.0625 | ok @ 0.5625 |
| **1.1（改后）** | ok @ 1.0625 | ok @ 0.5625 |

**修法**：`ZombieStepUp.STEP_HEIGHT` 1.0 → **1.1**。不是恰好 1.0625 是为了留 0.05 余量（万一上游改膨胀量）；
1.1 不在 0.0625 网格上，所以 Sable 实际采样仍落在 1.0625，抬脚后的回弹只有 0.0625 格。
原版逻辑不受影响：`Entity#move` 用 `collectCandidateStepUpHeights` 取**真实碰撞面高度**，不看这个值本身。

真机确认（临时探针，已删）：`easyStepUp enabled=true stepHeight before join=0.6 after join=1.1`。

**如果以后还不放心**：把 `enableEasyStepUp` 关掉（默认 true），僵尸回到原版 0.6，靠 AI 自己跳 1 格——
代价是失去“不跳就上台阶”的手感。

## 10. 物理结构（Sable 子级）支持（2026-12-02）

**问题**：僵尸在实地上会爬栅栏、抓 ledge、找落点跳，上了 Sable 物理结构后全部失效。

**根因**：Sable 的子级方块**不在世界坐标里**——它们存在同一个 `Level` 中，但按子级的**局部坐标**寻址
（Sable 自己的 `mixin/climbing_sub_levels/LivingEntityMixin` 处理梯子时就是这个套路）。所以：

- `level.getBlockState(worldPos)` 在结构上永远是空气 → 攀爬/跳跃的候选方块一个都找不到；
- `level.noCollision(...)` 完全不知道子级存在（Sable 只给玩家/箭类打了补丁）→ "落点是否空"永远判空。

**做法**：新增薄桥接层，而不是把攀爬逻辑重写一遍。

| 类 | 职责 |
|---|---|
| `StructureProbe` | 唯一入口：`stateAt / solidAt / surfaceY / blocksMotionAt / hasFluidAt / canOccupy`。无 Sable 时逐字节等于原版调用 |
| `SableStructureAccess` | 唯一持有 Sable 类型的类：`getAllIntersecting` + `logicalPose().transformPositionInverse` 读局部方块；`blocked()` 用角点变换做子级碰撞 |
| 调用点 | `ClimbShared`、`ZombieClimbing`、`ZombieLedgeGrab`、`ZombieParkour`、`ZombieAggressivePathfinding`、`ZombieReach`、`ZombieSqueeze`、`HuskCrawl`、`ZombieSickness`、`SickPose` 共 ~20 处 |

**软依赖**：
- `libs/sable.jar` + `libs/sable-companion.jar`（从 sable.jar 的 `META-INF/jarjar/` 解出）全部 `compileOnly`；
  产物 jar 内**不含任何 Sable class**（已核验）。Sable 为 PolyForm Shield，不可再分发。
- `neoforge.mods.toml` 声明 `type="optional"` + `ordering="AFTER"`。
- `StructureProbe.bootstrap()` 用 `ModList.isLoaded("sable")` 判定；未安装时 `SableStructureAccess` **永不加载**。
- 配置 `abilities.enableStructureSupport`（默认 true）可一键关掉。

**一个必须记住的坑**：NeoForge 21.1 的依赖字段是 **`type`**（`required` / `optional` / `incompatible` / `discouraged`），
旧写法 `mandatory=false` **被静默忽略并落回默认 REQUIRED** —— 结果就是"可选依赖"变成硬依赖，没装 Sable 直接崩在 pre-load。
`mandatory=true` 之所以看起来能用，只是因为默认值本来就是 REQUIRED。

**已验证**（都跑在开发服务器上）：

| 场景 | 结果 |
|---|---|
| 没装 Sable | `sable=false enabled=false probes=9 mismatches=0` —— 9 个探针点（栅栏柱/墙/玻璃/铁栏杆/梯子/空气/地面）逐项与 vanilla 比对全等 |
| 真装 Sable 2.0.6 | `sable=true enabled=true probes=9 mismatches=0` —— 走完整 Sable 路径（空间查询 + 位姿逆变换 + 局部读块），无 `NoClassDefFoundError`、无 API 不匹配 |
| 产物 | jar 内无 `dev/ryanhcode/*`，也无 companion class |

**未验证 / 已知边界**：
1. **没在真实结构的栅栏上实走过**（开发环境没有可搭的结构存档）。攀爬/跳跃在结构上的实际表现需要实机确认。
2. **旋转/倾斜的结构上会退化**：现有攀爬逻辑是在世界整数网格上找方块列，只有结构**未旋转或仅整格平移**时局部网格才与世界网格对齐；旋转后查到的局部坐标是小数，多半找不到方块列 → 表现为"不爬"，不会崩。
3. `canOccupy` 对旋转结构是**保守**估计（世界 AABB 八角点变换后取局部 AABB），可能拒绝钻进狭窄处，但不会穿墙。
4. 结构上的**破玻璃**（`ZombiePursuitEvents.tryBreakGlass`）仍是世界专属：要破坏子级方块得走 Sable 自己的方块移除路径，未做。
5. 每个方块查询会走一次 `getAllIntersecting` 空间查询；已按 `(Level, tick, BlockPos)` 做线程内缓存，但僵尸群在船上时仍是新增开销，后续可按实体维度缓存。

**实机验证步骤**（建议顺序）：
1. 平地：确认僵尸攀爬/ledgrab 仍正常（回归）。
2. 造一条带栅栏的结构，僵尸站在结构上追击：看是否起爬。
3. 僵尸从地面朝结构迈步：看 1 格台阶（步高 1.1 已修）与栅栏攀爬是否都生效。
4. 观察是否有僵尸卡在结构边缘（可能是 §3 的保守碰撞）。

## 11. 循声机制（2026-12-02）

**需求**：破坏方块、放置方块、奔跑都要能吸引一定范围内的僵尸，**不要求僵尸看得见目标**。

### 实现

`ZombieHearing`（GAME bus）：

| 噪声源 | 事件 | 默认半径 |
|---|---|---|
| 破坏方块 | `BlockEvent.BreakEvent`（取消的不算、只认可挖玩家） | 24 |
| 放置方块 | `BlockEvent.EntityPlaceEvent`（只认玩家放置） | 18 |
| 奔跑 | `PlayerTickEvent.Post` + `isSprinting() && onGround() && !isShiftKeyDown()`，每 10 tick 一次 | 12 |

每声噪声对范围内（`getEntitiesOfClass(Zombie.class)` + 距离二次比较）每只僵尸做两件事：

1. **近距离锁敌**（≤ `lockOnRadius` 12）：把玩家设为 target，并**记进 `HEARD` 缓存**。
2. **远距离循声**（半径内、锁敌外）：只在 `NOISE_*` 状态里记下声源坐标 + 到期时间，僵尸自己走过去。

### 两个必须知道的坑

1. **`setTarget` 一 tick 就被清了**。僵尸的目标选择是 `NearestAttackableTargetGoal(this, Player.class, true)`，第三个参数 `mustSee = true` —— 看不见的 target 在下一次 `targetSelector.tick()` 里 `TargetGoal.stop()` → `setTarget(null)`。所以 `HEARD`（`Map<僵尸UUID, (Player, until)>`，瞬时、不落盘）每 tick 在 `ZombiePursuitEvents` 的「无有效目标」分支里重新断言，这才是「隔墙听见」能站住的原因。
2. **导航目标别用玩家脚的 Y**。`moveTo(x, 玩家Y, z)` 在玩家站在方块上/悬空时经常直接找不到路径（表现为僵尸原地不动）。改成 `moveTo(x, 僵尸自己的Y, z)`，让寻路自己决定高度。

### 与既有系统的衔接

- 插在 `ZombiePursuitEvents#onLivingTick` 的 `if (!validTarget)` 分支最前面：`ZombieHearing.tickInvestigation(zombie)` 返回 true 就直接 return，不会掉进 `returnToCalm`。
- 锁敌后走原版的告警停顿（20 tick + `zombie_alert`）→ 追击，动画/音效/近战全部复用。
- **白天着火的僵尸不吃噪声**：`onLivingTick` 的 `isOnFire()` 分支先走 `tickBurning`（恐慌乱跑并清目标），这是原作者的设计，没有改。
- 噪声对 Sable 子级上的僵尸同样有效（半径是世界坐标，与 §10 的方块探针无关）。

### 配置（`config/zombies_are_runners-common.toml` 的 `hearing` 段）

`enableHearing`(true) / `breakRadius`(24) / `placeRadius`(18) / `runRadius`(12) / `runIntervalTicks`(10) / `lockOnRadius`(12) / `investigateSeconds`(8)。

### 验证（开发服务器，干净存档 + 夜晚）

用 `FakePlayerFactory.getMinecraft(level)` 当声源，三只僵尸分别放在 6 / 18 / 40 格，发一声半径 24 的噪声：

```
locked on:     close=true  mid=false far=false
investigating: close=true  mid=true  far=false
t=20  close.target=FakePlayer  距离 5.61
t=40  close.target=FakePlayer  距离 5.50
t=60  close.target=FakePlayer  距离 1.00
t=80  close.target=FakePlayer  距离 1.87   ← 贴身绕圈
mid:  investigating=true  走了 6.30 格的路径，到声源距离 18.85 → 14.99
```

无异常。踩到的测试陷阱记一下：白天跑这套测试会**误判**——僵尸在阳光下着火，`tickBurning` 先清掉目标并进入恐慌，看起来像"没有循声"，其实是着火分支优先。测试前把时间设成夜晚（或给僵尸戴头盔）。

## 12. 爬行通过低洞 + 碰撞箱 mixin 的致命错挂（2026-12-02）

**需求**：僵尸能改变碰撞箱高度，钻过 1 格 / 1.5 格高的洞口，并播放和尸壳一样的爬行动画。

### 重要发现：尺寸 mixin 一直是死的

1.21.1 的 `LivingEntity#getDimensions(Pose)` 是 **`final`** 且**重写了** `Entity` 的同名方法：

```java
// Entity.java:3267
public EntityDimensions getDimensions(Pose p) { ... }

// LivingEntity.java:3344
public final EntityDimensions getDimensions(Pose p) { ... }   // ← 虚拟分派到这里
```

原先的 `HuskCrawlMixin` / `SickLieMixin` / `ZombieSwimEyeHeightMixin` 都挂在 `@Mixin(Entity.class)` 上注入
`getDimensions` —— 对任何 `LivingEntity` 子类**一次都不会执行**。也就是说：**移植版里尸壳爬行的碰撞箱从来没变过**，
sick 躺卧和游泳的箱子同理。（我当时 grep 的是 `public EntityDimensions getDimensions(`，漏了 `final` 关键字，所以判定成
「LivingEntity 不再重写 getDimensions」——错的。）

修法：新增 `mixin/LivingEntityDimensionsMixin`（`@Mixin(LivingEntity.class)`，final 方法可以注入、只是不能被子类覆盖），
把五种姿势的箱子收进一条优先级链：

| 优先级 | 姿势 | 箱子 |
|---|---|---|
| 1 | `ZombieSqueeze.isProne` 匍匐 | 0.6 × 0.5 |
| 2 | `HuskCrawl.isLow` 爬行（尸壳 + 低洞） | 0.6 × 1.0 |
| 3 | `ZombieSqueeze.isDuck` 蹲 | 0.6 × 1.5 |
| 4 | `ZombieSickness.isLow` 病躺 | bodyWidth × bodyHeight |
| 5 | `ZombieSwim.isHumanSwimmer` 人泳 | 0.6 × 0.6 |

三个旧 mixin 只保留 `getEyeY` / `getEyeHeight`（这两个方法确实定义在 `Entity` 上，注入有效）。

### 低洞判定（新逻辑）

`HuskCrawl.shouldCrawlThroughGap`：任意僵尸（不再限尸壳），前探 0.55 / 0.9 两格——

```
站立箱（0.6×1.95）进不去  &&  爬行箱（0.6×1.0）进得去  →  开始爬
```

- 已经在爬时，只要 `canStandUp()` 为假就继续爬（否则会在洞里站起来卡住）；
- 出水、骑乘、潜行、攀爬中、ledged、跑酷跳时不爬；
- 没有目标且导航已完成（纯发呆）时不爬；
- 用 `StructureProbe.canOccupy` 判定，因此 **Sable 子级上的低洞同样生效**（§10）。

配套：`ZombieAggressivePathfinding` 新增分支——当 `HuskCrawl.isUnderLowCeiling(zombie)`（在洞里且站不起来）时
直接朝目标推 `deltaMovement`，因为原版寻路对 1.95 高的实体根本不会规划出 1 格高的路，光靠 MeleeAttackGoal 会原地杵着。
出洞后寻路恢复正常。

动画**不需要改**：`ZombiePursuitModel`（ZOMBIE 与 HUSK 两个渲染器共用）本来就每帧读 `HuskCrawl.amount(zombie, partialTick)`
并调 `FreshStyle.crawl(...)`，没有类型判断。箱子一变，动画自动跟上。

配置：`abilities.enableCrawlThroughGaps`（默认 true）。箱子高度/宽度常量在 `HuskCrawl.LOW_HEIGHT` / `LOW_WIDTH`。

### 验证（封闭走廊，只有 1 格高的一处卡口）

自建 9 长 × 1 宽 × 2 高走廊，中间一根柱子把净高压到 1 格；僵尸一端、目标另一端，两端封死（绕不过去）。

```
pinch 列: Stone(地板) Air(1格洞) Stone Stone
t=50  pos=(46.57) bb=1.00 low=true        ← 缩到 1.0 后钻过 pinch(x=47)
t=60  pos=(49.38) bb=1.00 low=true        ← 已在对侧
t=80  pos=(49.59) bb=1.50 low=false       ← 出洞，先过渡到 duck 1.5
t=90  pos=(49.59) bb=1.95 low=false       ← 完全站起
RESULT: sawLow=true minBb=1.00 passedAt=53 finalX=49.59
```

`getDimensions(STANDING).height()` 跟着箱子一起变（1.95 → 1.0 → 1.5 → 1.95），说明 mixin 真的生效了。

1.5 格高（下界半砖做顶）走同一条路径：爬行箱 1.0 < 1.5，同样穿得过，动画一致。

## 13. 物理结构上的转圈 / 攀爬失效（2026-12-02）

### 13.1 原地转圈

**根因**：两套系统每 tick 各写一次 yaw，方向相反时就是 20 Hz 来回甩：

| 系统 | 行为 |
|---|---|
| `ZombieAggressivePathfinding#push` | 朝**目标**方向**瞬间** `setYRot`（无插值） |
| `ClimbShared#faceYaw`（爬/ledged/reach/病靠墙） | 朝**要抓的东西**转，每次最多 25~35° |

在船甲板上这是必然冲突：一侧是栏杆（触发攀爬），另一侧是你（触发推目标）。原本只在
`isClimbing` / `isBusy` 期间才跳过推目标，而**准备阶段**（找栏杆、跳跃中）两边都在写。

**修法**：`ClimbShared` 加朝向锁（`FACING_LOCK_TICKS = 4`，`WeakHashMap<Mob, expiry>`）。
`faceYaw` 写完就上锁；`ZombieAggressivePathfinding#push` 在锁内只推速度、**不写 yaw**；
跑酷跳中同样不写。谁最近一次接管朝向，谁就在 4 tick 内说了算。

### 13.2 该爬不爬

**根因**：`ZombieClimbing.tryStart` 只沿**世界坐标的四个正方向**找可爬列：

```java
int sx = dx >= 0 ? 1 : -1, sz = dz >= 0 ? 1 : -1;
Plan plan = xMajor ? planFor(zombie, sx, 0) : planFor(zombie, 0, sz);   // 只有 4 向
```

物理结构上的栏杆极少正好落在世界轴上（结构可以转、僵尸斜着接近），四向探针全部落空 →
明明栏杆就在眼前也不爬。

**修法**：四向都失败后补一个**斜向**探针 `planFor(zombie, sx, sz)`。

### 13.3 地表结构上的方块探针越权

**根因**：`StructureProbe.stateAt` 原来**无条件优先**子级方块。子级的世界 AABB 覆盖的是整个盒子，
对**放在地表**的结构来说，这个盒子里还包含地形位置——僵尸站在旁边的地面上，探针却回答"这是船体方块"，
于是 `solidAt / isFree / canOccupy` 和僵尸实际能碰到的东西对不上，寻路与攀爬判定跟着乱。

**修法**：`sample()` 先看世界方块——**世界方块挡住移动就直接用世界，不再问子级**；只有世界那边是空气/水/草这类
"挡不住移动"的东西时才查子级。无 Sable 时完全等价于原版调用。

### 13.4 步高 1.1 → 1.125

按需求改成 1.125（Sable 采样网格的第 18 格：`18 × 0.0625`），比 1.0625 多留一格余量。

### 验证

- `stepHeight before=0.6 after=1.125`（探针，跑完即删），无异常。
- 无 Sable 时 `stateAt` 走原版分支（`enabled()==false` 直接返回世界方块），等价性不受影响。
- **转圈与攀爬这两条只能在你的实例里验**（我这里没有可搭建物理结构的存档）：建议
  1) 在船上追击时观察是否还有原地打转；
  2) 斜着朝栏杆跑，看是否开始爬；
  3) 船贴地放的场景，确认僵尸不再"隔空卡住"。
