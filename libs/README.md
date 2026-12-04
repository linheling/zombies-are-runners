# libs/ — 仅编译期依赖，不随产物分发

| 文件 | 来源 | 用途 |
|---|---|---|
| `sable.jar` | 游戏实例 `mods/sable-neoforge-1.21.1-2.0.6.jar` | 编译期符号（`Sable.HELPER`、`SubLevel`） |
| `sable-companion.jar` | 从 `sable.jar` 的 `META-INF/jarjar/` 中解出 | 编译期符号（`SableCompanion`、`Pose3dc`、`BoundingBox3d`） |

Sable 采用 PolyForm Shield 许可，**不可随包分发**。二者均为 `compileOnly`：
运行期由玩家的实例提供，本 mod 的 jar 内不含任何 Sable / companion class。
`StructureProbe` 通过 `ModList.isLoaded("sable")` 判定，未安装时整条 Sable 路径不会加载。
