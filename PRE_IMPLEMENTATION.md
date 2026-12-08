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

## 1.0.2 修改前追加审查（2026-11-22）

用户报告：重锤仍可消耗授权玩家护甲耐久，并要求全面审查。截图实际核心为 Luminol 1.21.11-DEV，构建时间 2026-11-20T12:02:16Z；“Previous version”显示的 311f4dc 不是当前构建提交。公开 LuminolMC/Luminol 源码地址返回 404，无法确认此构建的私有/下游修改。

|分类|入口与完整调用链|当前上下文 / 所有者|跨边界数据|终止与清理|规则|
|---|---|---|---|---|---|
|uncertain（原始根因）|重锤攻击 → LivingEntity.actuallyHurt → Player.hurtArmor → ItemStack.hurtAndBreak → PlayerItemDamageEvent|被击玩家 Region / 被击玩家|无|事件返回|6、8；所核 Paper/Folia 路径应可取消，缺当前 Luminol 源码、插件清单与复现日志，不能认定重锤绕过标准事件|
|suggested_fix（加固）|PlayerItemDamageEvent → HIGHEST 监听器 → 取消；后续插件若仅解除取消，旧版保留正损耗|被击玩家 Region / 同玩家|无|事件返回，无物品缓存|6、8；同时清零正损耗并取消；已取消但保留正损耗的授权事件也清零；不在 MONITOR 修改事件|
|must_fix|reload 指令 → busy=true → scheduler.runAsync 提交异常或拒绝 → 未执行 finally|指令上下文 / 共享忙状态|原子 boolean|提交失败/拒绝立即复位，成功仍由异步 finally 复位|1、2、8|
|must_fix|命令方块/命令矿车/代理执行重载 → 异步结束 → reply 将所有非玩家送 Global|原发送者上下文 → Async → 错误 Global / 真实 Region 或代理调用者|CommandSender live 引用|统一只接受已声明支持的玩家/本地控制台/RCON；其余发送者在原上下文返回中文提示|6、8|
|suggested_fix|启动中链接错误 → configuration.snapshot()==null → 错误提示二次空指针|启动上下文 / 生命周期|无|空值保护；链接/配置失败统一从内置启动消息降级，不依赖正在失败的 Adventure|8|
|suggested_fix|配置重载 → 只校验字符串类型 → 运行时渲染失败；消息占位替换递归污染|Async 解析 → Region 消息 / 不可变快照|仅字符串|发布前验证文本可渲染；占位替换仅一次，不再处理替换内容|2、8|
|defer|真实服务器重锤+致密/突破附魔、第三方直接改 Damageable/NMS、MONITOR 非法写事件|未知第三方上下文|未知|需实际目标核心和插件日志，不引入跨 tick 还原背包或永久 Unbreakable 标记|6、8|

其它扫描：无传送；无五种被列出事件监听；唯一 static 可变值是检测 boolean；任务集合并发安全；消息集合不可变；无阻塞 Future 等待、重复任务或玩家缓存。后续审查应单独验证调度任务完成/取消/晚绑定句柄的竞态。
