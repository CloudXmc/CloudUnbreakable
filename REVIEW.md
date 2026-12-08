# Folia 1.21.11 静态审查与交付验证

审查目标版本：Folia 1.21.11。此文件记录静态审查、编译和自动化逻辑测试，不构成真实服务器运行测试。

## 修改前记录

见 PRE_IMPLEMENTATION.md，列出入口、完整链路、上下文/所有者、跨边界载荷、清理方式以及 must_fix/suggested_fix/defer/uncertain 分类。项目从零创建，未变更现有插件行为或接口。

## 第一遍：功能与范围

- 只实现 cloud.use 玩家的正常装备/手持耐久损耗取消，增加必要的配置管理和重载命令。
- 事件 → 所属上下文检查 → DurabilityManager → 只读配置快照 → PermissionService → Bukkit hasPermission → 取消事件。
- 不扫描背包，不替换/复制物品，不写入永久无法破坏标记，不定时补耐久。
- cloud.use 默认 false；cloud.admin 默认 op，两者互不继承。LuckPerms 通过 Bukkit 权限契约集成。
- API、主类、配置、命令执行/补全、监听器、管理器、工具、lib 适配分别分层。

## 第二遍：Folia 与性能（规则 1—7）

1. onEnable 通过 RegionizedServer 类存在性检测一次，缓存于 static 字段；之后不反射。SchedulerUtil 使用直接官方 API 调度，无反射调度。
2. 已扫描全部共享集合：任务注册表用 ConcurrentHashMap.newKeySet；配置消息 Map.copyOf 不可变且 volatile 完整发布；解析中的 HashMap 为方法局部，不跨线程共享。没有玩家表、背包表或权限缓存。
3. 所有异步和回复任务走 SchedulerUtil；Bukkit.getScheduler 只出现在该封装的非 Folia 分支。没有业务层直接旧调度器调用。
4. 没有传送功能，也没有 teleport/teleportAsync 调用，无需为本任务添加传送接口。
5. 没有注册 PlayerRespawnEvent、PlayerTeleportEvent、PlayerChangedWorldEvent、WorldLoadEvent、WorldUnloadEvent 监听器。未将提供的事件列表当作这些事件在目标核心上可用性的实测结论。
6. PlayerItemDamageEvent 正常在玩家所属上下文执行；额外用 Bukkit.isOwnedByCurrentRegion(entity) 检查。非 Folia 才用 isPrimaryThread。异步重载只读取文件和不可变配置，玩家引用仅作实体调度句柄，玩家消息回到实体上下文发送。
7. Region/Entity 调度统一 Math.max(1L, ticks)，未强行同 tick、未阻塞等待。耐久逻辑直接运行于已经拥有的事件上下文，没有使用调度绕过 1 tick 规则。

## 第三遍：生命周期与资源（规则 8）

- 不读取/写入库存内容，不生成或复制掉落物，因此没有额外的物品转移事务或重复写入路径。
- 没有 Future.get/join、网络/数据库访问或 Region 线程磁盘重载。配置读写仅在启动初始化或异步任务内。
- 配置读入完整校验后才替换；关闭期间禁止发布旧任务结果。
- SchedulerUtil 注册每个任务，完成/实体退休/取消后移除；任务句柄晚绑定也能处理已完成或已停用情况。
- onDisable 先关闭重载管理器，取消并清空任务，注销监听器、释放命令执行/补全引用，最后关闭配置并清理主类实例字段。
- 没有静态 Player/Entity/World/Inventory/Plugin 引用，没有自建线程池、HTTP 客户端、重复任务或增长型玩家缓存。
- 正在运行的配置文件读取无法靠任务取消强制中断；结束后会检查生命周期并丢弃发布/回复。没有阻塞等待该 IO 完成。

## 核心依据与规则差异

- Folia ver/1.21.11 的 gradle.properties 指定 Paper commit `79c77f5d7d409b692b67f75e03e5c138a9283fad`。
- 已读取该提交的 `paper-server/patches/sources/net/minecraft/world/item/ItemStack.java.patch`：玩家正向耐久损耗会调用 PlayerItemDamageEvent，取消后 return；防破损损耗分支也检查取消。
- 读取了 Folia 对应 Region Threading Base 补丁并搜索该损耗事件，未见覆写此取消路径。
- 现代 Paper 同样包含调度 API，所以不能仅凭 getRegionScheduler 等方法存在就识别 Folia；采用规则允许的类检测。
- “业务仅标准 Bukkit API”和“必须用官方 Folia 调度 API”在封装层存在必要例外；已将 Paper/Folia 调度调用集中在 SchedulerUtil，未引入 NMS。
- 具体源码对应链接：
  - https://github.com/PaperMC/Folia/blob/ver/1.21.11/gradle.properties
  - https://github.com/PaperMC/Paper/blob/79c77f5d7d409b692b67f75e03e5c138a9283fad/paper-server/patches/sources/net/minecraft/world/item/ItemStack.java.patch

## 已验证 / uncertain / defer

- 已验证：Maven package 成功，16 项测试全部通过；JAR 仅含本插件类与资源；主类字节码 major 65（Java 21），plugin.yml 目标 1.21.11、权限和 libraries 声明已解析测试。
- uncertain：实际 Folia 1.21.11 服务端启动、多人跨区、真实 LP 权限传播、物品客户端显示及所有装备场景；未提供测试服和日志，不声称实测通过。
- defer：第三方直接写 ItemMeta/NMS 或覆写事件取消状态；当前不介入第三方实现。
- plain Bukkit/Spigot/Paper 分支保留标准兼容路径，但未对每种核心完成运行验证；本次交付基准是 Folia 1.21.11。

发布版本 1.0.1：在首次 1.0.0 构建后递增版本，加入所属上下文检查和自动化验证。后续发布应继续递增版本。
