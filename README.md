# Zombies Are Runners — NeoForge 1.21.1 移植

原作者 **SkeletRonChic** 的《Zombies Are Runners》1.7.0（Forge 1.20.1）移植到 **NeoForge 1.21.1**。

> 玩法不变：原版僵尸变成 Left 4 Dead 风格的“跑者”——会追、会翻墙、会扑高台、会爬、会破玻璃、会游泳、
> 会打架、会生病、会装死；外加 CEDA / 小丑 / 暴动 / 工人 / 堕落幸存者 / Jimmy Gibbs 这些特殊个体、
> 尸潮音乐、僵尸视野滤镜和三张唱片。

## 构建

```powershell
.\gradlew.bat build --offline      # JDK 21，Gradle 9.2.1
# 产物：build\libs\zombies_are_runners-1.7.0.jar（约 27 MB，基本都是 ogg 音效）
```

- `minecraft_version=1.21.1` / `neo_version=21.1.249`（本机 NeoForm 结果全在全局缓存里，可离线构建）。
- 开发运行：`.\gradlew.bat runServer`（先写 `run\eula.txt` 的 `eula=true`）、`.\gradlew.bat runClient`。

## 结构

| 层 | 内容 |
|---|---|
| 元数据 | `META-INF/neoforge.mods.toml`：modId `zombies_are_runners`，**1.21.1 必须显式 `modLoader="javafml"` + `loaderVersion`**；`[[mixins]]` 指向 `zombies_are_runners.mixins.json` |
| 注册 | `ZombiePursuitSounds` / `ZombiePursuitItems` / `ZombiePursuitParticles` / `ZombiePursuitData`（数据附件） |
| 配置 | `ZombiePursuitConfig`（`ModConfigSpec`，COMMON，`config/zombies_are_runners-common.toml`，与 1.20.1 同键名） |
| 网络 | `ZombiePursuitNetwork`：4 个 `CustomPacketPayload`（沙尘/尸潮音乐/小丑音乐/挨打音乐），服务端→客户端 |
| 行为 | 事件类（`ZombiePursuitEvents` 等）+ 每 tick 判定 + 若干 `Goal` 子类 + **10 个 Mixin**（清单以 `zombies_are_runners.mixins.json` 为准） |
| 客户端 | 三个渲染器（Zombie/Husk/Drowned 替换）+ 模型 + 图层 + 姿势动画 + 粒子 + 音乐实例 + HUD 图层 |
| 资源 | 完全沿用原 `zombie_pursuit` 命名空间：音效 251 个、贴图 18 张、唱片模型、`assets/minecraft/sounds.json` 原版音效覆盖 |

## 方块标签（可数据包扩展）

僵尸“能爬什么 / 能看穿什么 / 能隔什么打人”全部由标签决定，不再写死 `instanceof FenceBlock`：

| 标签 | 作用 | 默认内容 |
|---|---|---|
| `zombies_are_runners:climbable` | 能攀爬的方块 | `#minecraft:fences`、`#c:fences`、`#minecraft:walls`、`#minecraft:climbable`（梯子/藤蔓/脚手架）、`minecraft:iron_bars` |
| `zombies_are_runners:see_through` | 能透视并锁定目标的方块 | `#minecraft:fences`、`#c:fences`、`#c:fence_gates`、`minecraft:iron_bars`、`#c:glass_blocks`、`#c:glass_panes` |
| `zombies_are_runners:reach_through` | 能隔着攻击的薄屏障 | `minecraft:iron_bars`、`#c:glass_blocks`、`#c:glass_panes` |

文件在 `data/zombies_are_runners/tags/block/`。模组只要把自己的栅栏加进 `c:fences`、玻璃加进
`c:glass_blocks`，僵尸就自动认；没有打标签的方块还有一层按名字的兜底（`glass/window/pane/bars/grate/...`）。
想关掉梯子攀爬，把 `climbable.json` 里的 `#minecraft:climbable` 删掉（或用数据包 `replace` 覆盖）即可。

攀爬落点的“顶面高度”也从写死的 `铁栏杆 ? 1.0 : 1.5` 改成读方块**实际碰撞箱高度**，模组方块形状不同也能算对。

## 已知取舍

见 [PORTING.md](PORTING.md)，一句话总结：post-processing 光影链没搬（1.21 换了格式，且它只做了个恒定调色，
现在用 HUD 图层等效实现），其余行为按原逻辑一一对应。

## 爬行

任何僵尸遇到 **1 格 / 1.5 格高**的洞口时会自动缩碰撞箱（0.6 × 1.0）爬过去，用的是和尸壳一样的爬行动画；出洞后先过渡到 1.5 再站回 1.95。

判定：前方 0.55 / 0.9 格处「站立箱进不去、爬行箱进得去」就开始爬；洞里只要站不起来就一直爬。开关 `abilities.enableCrawlThroughGaps`。
（顺带修掉一个老 bug：`LivingEntity#getDimensions` 在 1.21.1 是 `final` 且重写了 `Entity` 的版本，原先挂在 `Entity` 上的尺寸 mixin 对生物从未生效——尸壳爬行的碰撞箱从来没变过。）

## 循声

破坏方块、放置方块、奔跑会发出噪声，吸引范围内的僵尸——**不需要僵尸看得见你**。

| 噪声 | 默认半径 | 行为 |
|---|---|---|
| 破坏方块 | 24 格 | 12 格内直接锁定你；12~24 格走过来查看 |
| 放置方块 | 18 格 | 同上 |
| 奔跑（每 10 tick 一次） | 12 格 | 同上 |

配置在 `hearing` 段：`enableHearing` / `breakRadius` / `placeRadius` / `runRadius` / `runIntervalTicks` / `lockOnRadius` / `investigateSeconds`。
注意：**白天着火的僵尸不吃噪声**（恐慌分支优先），这是原设计。

## 兼容性

- **Sable 物理结构（子级）**：攀爬、ledge grab、跑酷跳跃、隔窗攻击、视线判定都会把子级方块当成世界方块看待 —— 僵尸在船上也能爬栅栏。需要装 Sable（`sable-neoforge` ≥ 2.0）；没装时行为与原版完全一致。开关 `abilities.enableStructureSupport`。Sable 全程 `compileOnly`，产物内不含任何 Sable class。细节见 PORTING.md §10。
- **Sable 物理结构上的台阶**：僵尸步高设成 1.125（不是 1.0）。Sable 的抬脚探测会把实体盒每边放大 0.05、并按 0.0625 步长只测到 `<= 步高`，恰为 1.0 时永远卡在 1 格台阶上。细节见 PORTING.md §9。
- 不想要「不跳就上台阶」这个能力就把配置 `abilities.enableEasyStepUp` 关掉，僵尸恢复原版 0.6 步高、靠 AI 自己跳台阶。
- 构建时需要 `libs/sable.jar` 与 `libs/sable-companion.jar`（只用于编译，来源与许可见 `libs/README.md`）。

## 许可

原模组 MIT（`mods.toml` 原文）。移植代码沿用 MIT；音效与贴图版权归原作者。
