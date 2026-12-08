# CloudUnbreakable 编码前审查

目标：Folia 1.21.11，Java 21；标准 Bukkit 业务事件与权限，官方 Paper 调度 API 仅限封装层。全新项目，没有既有代码可迁移。

|分类|入口与完整调用链|当前上下文 / 所有者|跨边界数据|终止与清理|规则|
|---|---|---|---|---|---|
|must_fix（设计约束）|ItemStack.hurtAndBreak → PlayerItemDamageEvent → DurabilityListener → PermissionService → cancel|玩家所属 Region / 玩家|无；只在事件内访问玩家与事件|事件返回，不保存 Player、Inventory、ItemStack|2、6、8|
|must_fix（设计约束）|onEnable → FoliaRuntime.detect → SchedulerUtil|启动上下文 / 插件生命周期|缓存 boolean|检测仅一次，后续读取缓存|1、3|
|must_fix（设计约束）|reload 指令 → SchedulerUtil.runAsync → 配置读取 → 原子发布 → SchedulerUtil 回复|玩家 Region 或控制台 → Async → Entity/Global|不可变配置快照；玩家仅作为调度句柄，异步不读取其状态|限制同时一次重载；任务完成/取消移出并发集合，disable 取消全部|1、2、3、6、7、8|
|suggested_fix|配置与消息在并行 Region 读取|多 Region / 共享配置|Map.copyOf 不可变快照|单次原子替换，停用释放引用|2、8|
|defer|其它插件直接改 Damageable 元数据、覆写事件、NMS 修改耐久|第三方未知|未知|本插件无法拦截未触发事件的修改|8|
|uncertain|真实 Folia 1.21.11 启服、多人跨区、LP 权限切换|没有运行中的测试服务器|无|交付编译验证及实服验收步骤，不冒充运行测试|全部|

核对来源：Folia ver/1.21.11 的 gradle.properties 指定 Paper commit 79c77f5d7d409b692b67f75e03e5c138a9283fad；已读取该提交 ItemStack.java.patch，玩家正向耐久损耗事件被取消后立即 return。PlayerItemDamageEvent 本身是 Bukkit 标准事件。不使用规则 5 列出的五种事件，也不使用传送逻辑。

规则差异说明：不能以“是否有调度 API”区分现代 Paper 与 Folia，因为现代 Paper 也有这些 API。使用规则允许的 RegionizedServer 类存在性检测。业务逻辑仅使用 Bukkit API；官方 Paper 调度 API 是规则 1 的必要例外，集中在封装层，禁止反射调度。
