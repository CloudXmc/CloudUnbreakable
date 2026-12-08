# CloudUnbreakable 1.0.1

开发者：xWtree；项目组织：https://github.com/CloudXmc

目标：Folia 1.21.11，Java 21 或更新版本。业务层使用标准 Bukkit 事件与权限接口，调度兼容层使用官方 Paper/Folia API。

## 功能

拥有 `cloud.use` 权限的玩家，正常游戏过程中穿戴的护甲、鞘翅，以及主副手工具、武器、盾牌等不再消耗耐久。没有权限的玩家维持原版行为。权限每次事件实时判断，不缓存；LuckPerms 授权或撤权后，对后续损耗事件生效。

插件取消 `PlayerItemDamageEvent`，不会修改物品的 Unbreakable/NBT 属性，不会恢复已经损失的耐久。保护随玩家权限生效，物品交给未授权玩家后正常损耗。它不会阻止物品被丢弃、熔岩烧毁、清理插件删除、死亡掉落，也不提供装备防掉落功能。

## 安装与授权

1. 将 `CloudUnbreakable-1.0.1.jar` 放入服务器 `plugins/` 目录。
2. 正常重启 Folia 1.21.11；首次启动会生成 `plugins/CloudUnbreakable/config.yml`。
3. 安装 LuckPerms 时，执行以下命令；控制台执行时去掉开头的 `/`。

```text
/lp user 玩家名 permission set cloud.use true
```

给整个权限组开启：

```text
/lp group 组名 permission set cloud.use true
```

显式关闭某玩家的保护（也可覆盖组继承）：

```text
/lp user 玩家名 permission set cloud.use false
```

`cloud.use` 默认 `false`，包括 OP 在内都需要授权。插件并不强制依赖 LuckPerms，任何通过 Bukkit 权限接口授权的权限插件均可集成。

## 配置与指令

`enabled: true` 开启保护，`false` 关闭；修改文件后执行：

```text
/clouddurability reload
```

重载权限为 `cloud.admin`，默认 OP/控制台拥有；该权限不会自动授予 `cloud.use`。执行类与 Tab 补全类分离。消息统一从 config.yml 读取，支持 MiniMessage、RGB、多色渐变。

重载在异步调度中读取磁盘，只允许同时一次。语法或类型错误会保留原配置并给出中文提示；玩家回复经实体调度器执行，至少延迟 1 tick。不要使用服务端 `/reload` 或热卸载工具替代此配置重载命令。

## 依赖与构建

成品仅包含插件自身代码。Paper API 由服务器提供，MiniMessage 与 Legacy serializer 通过 plugin.yml 的 libraries 声明由服务器运行时下载；首次加载需要能够访问依赖仓库。库加载器在 onEnable 前发生的下载失败由服务器报告；进入 onEnable 后可捕获的缺库错误会给出中文提示并停用插件。

依赖适配与 Vault、PlaceholderAPI 预留骨架见 `lib/`。当前无需数据库、经济服务或占位符扩展，未引入这些外部 API。

```text
mvn clean verify
```

需要 Maven 3.9+、JDK 21+。发布前手动递增 pom.xml 的项目版本，plugin.yml 和 JAR 文件名由该版本自动生成。源码通过 Paper API 1.21.11-R0.1-SNAPSHOT 编译，字节码目标为 Java 21；没有使用 shade/assembly 打包依赖。

## 验证与限制

已完成编译和 16 项自动化测试，覆盖授权/撤权、总开关、配置快照更新、非所属线程拒绝处理、既有取消状态、零/负损耗、停用配置及配置和 RGB 消息解析。测试使用 API 与代理玩家验证逻辑，不是运行中的 Minecraft 玩家。

尚未在真实 Folia 1.21.11 上进行运行测试。`folia-supported: true` 只允许加载，不代表运行验证已完成。请在测试服对镐挖掘、剑攻击、护甲受击、盾牌格挡、鞘翅飞行、主副手和接近损坏的物品分别验证；并检查多人处于不同 Region 时的权限变更、重载与正常停服。

其它插件直接修改 ItemMeta/Damageable/NMS 耐久且不触发标准事件的行为不在本插件拦截范围；第三方插件在 HIGHEST 之后重新取消本插件的取消状态，也可能影响结果。升级核心后需重新核验。具体审查依据和生命周期说明见 REVIEW.md。
