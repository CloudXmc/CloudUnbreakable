# CloudUnbreakable 1.0.2 审查报告

日期：2026-11-22。适配基准 Folia 1.21.11 / Java 21。用户截图实际核心是 Luminol 1.21.11-DEV，构建时间 2026-11-20T12:02:16Z。“Previous version: ...311f4dc”是上一个版本，不代表当前构建提交。

此报告为静态审查、API 编译与自动化逻辑验证，不是实际 Folia/Luminol 服务器运行测试。没有当前 Luminol 构建源码、完整第三方插件清单或重锤复现日志；不能断言已经复现并根治用户服务器上的问题。

## 审查发现与处理

|分类|发现|处理及结论|
|---|---|---|
|uncertain|重锤使授权玩家护甲漏扣的实际根因|核对的 Paper/Folia 1.21.11 标准路径会触发 PlayerItemDamageEvent 且支持取消；LuminolMC/Luminol 公开接口返回 404，旧镜像为其它版本，不能用于证明用户构建行为。未假定重锤独自绕开标准事件|
|suggested_fix，已加固|旧版只取消事件且跳过已取消事件；后续插件如果只解除取消，正损耗仍在|HIGHEST 同时 setDamage(0) 和 setCancelled(true)，处理已取消但仍有正损耗的授权事件；不在 MONITOR 修改事件。大额损耗及后续解除取消的回归测试通过|
|must_fix，已修复|重载设置 busy 后，异步提交抛异常/关闭期间拒绝提交，异步 finally 无机会释放 busy|调度封装新增 tryRunAsync 返回提交结果，保持原 runAsync 公共入口；提交失败/拒绝在提交方 finally 复位；执行失败在异步 finally 复位|
|must_fix，已修复|非玩家命令来源全部被送 Global 回复，命令方块/矿车/代理来源所有者未保证|PermissionService 集中限定玩家/控制台/RCON；其它来源在当前指令上下文拒绝，避免异步持有后错误跨区回复|
|suggested_fix，已修复|初始化早期链接错误时配置快照可能不存在，错误处理再次空指针或依赖失败|启动兜底改用独立 UTF-8 startup.properties，完全不依赖 YAML 和 Adventure；不直接抛堆栈；停用日志放入 finally 清理结构|
|suggested_fix，已加固|消息仅校验 YAML 类型，未检查能否渲染；占位值可能被后续替换重复展开|发布配置前渲染检查，失败保留旧快照；占位替换只扫描原模板一次，并转义 MiniMessage 和正则替换特殊字符|
|defer|第三方直接设置 Damageable/ItemMeta/NMS，或者在之后同时改回正损耗并解除取消|不凭空推断第三方契约，不用跨 tick 还原背包、复制旧装备或永久 Unbreakable 标记绕过，避免恢复已移走物品等风险|

完整入口、当前上下文、真实所有者、跨边界载荷与资源终止条件，已在 PRE_IMPLEMENTATION.md 的 1.0.2 修改前追加审查记录。

## 第一遍：功能与范围

- 核心仍为 cloud.use 免耐久；检查被攻击玩家/事件玩家权限，不检查重锤持有者权限。不影响生命伤害、护甲减伤或重锤效果。
- 插件名、主类、cloud.use/cloud.admin 权限、主命令与 reload 子命令保持不变，版本从 1.0.1 更新为 1.0.2。
- 来源限制为明确仅玩家、本地控制台和 RCON 可重载；其它来源收到配置内中文说明。
- 已有 config.yml 可保留；新增 messages.unsupported-sender 缺省时从内置默认值补齐。
- 原公共构造器和调度入口保留；只新增用于提交结果、消息快照注入的入口，不反射修改第三方代码。
- 不扫描或改写背包，不修改物品元数据，不执行传送，不增加重复任务或玩家缓存。

## 第二遍：Folia 与性能（全部规则 1—7）

1. onEnable 检测一次 RegionizedServer 类并缓存 boolean，后续仅读缓存。反射调度为零。现代 Paper 也有调度方法，所以没有用方法存在性误识别 Folia。
2. 扫描全部共享集合：任务集合为 ConcurrentHashMap.newKeySet；配置消息 Map.copyOf，不可变且 volatile 完整发布；本地 HashMap 只在单次解析中使用。测试的 ArrayList 队列不进入成品，实际并发测试使用并发队列。
3. Bukkit.getScheduler 的全部调用仅在 SchedulerUtil 的非 Folia 分支；事件、命令和管理器无直接旧调度器入口。
4. 没有 teleport/teleportAsync 调用，不引入无关传送功能。
5. 没有注册 PlayerRespawnEvent、PlayerTeleportEvent、PlayerChangedWorldEvent、WorldLoadEvent、WorldUnloadEvent，不对这些事件在目标核心的可用性作未经验证结论。
6. 耐久事件在玩家所属上下文内处理，先用 isOwnedByCurrentRegion(entity) 检查所有权。只有非 Folia 才调用 isPrimaryThread。异步重载只有文件和文本处理，玩家引用仅作官方实体调度句柄；玩家回复回到实体上下文，控制台/RCON 回到 Global。
7. Entity/Region 调度强制 Math.max(1, ticks)。已拥有 Region 的同步耐久事件直接处理，不做同 tick 调度绕过；生产代码没有 Future.get/join、同步跨 Region 等待。

## 第三遍：生命周期与资源（规则 8）

- 未新增物品移动、掉落生成、复制或恢复路径；不会把被换下、死亡掉落或已销毁的装备重新放入背包。
- 每次异步重载在结束时释放 busy，且提交异常/拒绝也释放；同一管理器同时最多一次读取。八个并发调用只提交一个 IO 任务已测试。
- 每个调度任务都由封装登记，完成/实体退休/取消后移除；停用时取消并清空。晚绑定句柄在已完成或关闭时会取消，没有新增重复任务。任务追踪竞态本次为代码审查，未用真实服务器调度器压测。
- 配置从局部 YAML 解析到不可变快照，完整校验后在短临界区发布；close 与发布互斥。关闭后的 reload 在 IO 前直接拒绝，已开始读取的结果也不可在关闭后发布。
- 停用先关闭 ReloadManager，取消任务，再注销监听器、清除命令执行/补全引用，最后关闭配置并释放主类字段。已排队回复执行时再次检查 closed。
- 启动兜底 ResourceBundle 缓存在停用时显式清理。没有静态 Player/Entity/World/Inventory/Plugin 引用、自建线程池、HTTP 客户端或无界玩家缓存。
- 正在执行的磁盘读取无法靠任务取消强制中断；结束后丢弃关闭后的发布/回复，没有阻塞 Region 等待 IO。

## 核心核对依据与限制

核对了初次交付时 Folia ver/1.21.11 指向的 Paper 提交 79c77f5d7d409b692b67f75e03e5c138a9283fad：

- LivingEntity.actuallyHurt 使用 hurtArmor 应用护甲损耗，标准护甲路径进入 ItemStack 耐久处理。
- ItemStack.hurtAndBreak 正向玩家损耗创建 PlayerItemDamageEvent，取消后立即 return；未取消时读取 event.getDamage。防破损损耗分支也检查取消及零损耗。
- MaceItem 补丁涉及攻击逻辑；没有从这些上游源码得出“重锤独有耐久事件不可取消”的结论。
- EventPriority.MONITOR 的 API 契约禁止改事件，本次仍在 HIGHEST 执行修改。

这些上游核对不能代替当前 Luminol DEV 构建源码。与用户给出的规范存在的必要例外是：业务层使用 Bukkit 标准 API，调度包装必须直接使用官方 Paper/Folia API；没有使用 NMS 或反射调度。

参考：

- https://github.com/PaperMC/Folia/blob/ver/1.21.11/gradle.properties
- https://github.com/PaperMC/Paper/blob/79c77f5d7d409b692b67f75e03e5c138a9283fad/paper-server/patches/sources/net/minecraft/world/entity/LivingEntity.java.patch
- https://github.com/PaperMC/Paper/blob/79c77f5d7d409b692b67f75e03e5c138a9283fad/paper-server/patches/sources/net/minecraft/world/item/ItemStack.java.patch
- https://github.com/PaperMC/Paper/blob/ver/1.21.11/paper-api/src/main/java/org/bukkit/event/EventPriority.java

## 验证结果

Maven verify 成功，35 项测试，零失败、零错误、零跳过：

|测试类别|数量|覆盖|
|---|---:|---|
|耐久事件|15|权限开关/撤销、所有权拒绝、正损耗归零、已有取消、高额/整数上限损耗、后续仅解除取消、零/负值保持|
|配置与描述文件|7|YAML、权限默认值、不可变快照、无效重载保留旧值、关闭后拒绝 IO|
|重载管理器|7|提交异常/拒绝释放 busy、重叠请求、八线程并发提交、IO 失败后重试、停用抑制读取和排队回复|
|消息与启动错误|3|占位值不重复展开、MiniMessage/正则特殊字符转义、中文兜底|
|来源检查|2|玩家/控制台/RCON 接受，命令方块/矿车/代理拒绝，检查不读取 live state|
|RGB/渐变|1|官方运行库链接与中文/RGB 渲染|

JAR 目标字节码 Java 21（major 65），依赖未打包，使用原有服务器 libraries 声明下载。folia-supported: true 仅允许加载，不代表通过实服验证。

待实服核验：被击玩家 cloud.use 实际结果；重锤平击/下落重击、致密/突破附魔组合；其它装备与鞘翅；权限撤销；多人跨 Region；停服。若仍漏扣，需取得当前 Luminol 源码或服务端 JAR、完整插件清单和复现记录，才能定位绕过事件或其它监听器同时改写两项状态的路径。
