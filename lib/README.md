# 依赖与适配边界

成品 JAR 不包含任何第三方类。Paper/Folia API 使用 Maven provided，仅用于编译。MiniMessage 与 Legacy serializer 在 plugin.yml 的 libraries 声明，由服务器标准库加载器运行时远程下载；正常 Folia 同时已有 Adventure，实际类可复用服务器版本。首次启动需能访问 Maven Central，库解析失败可能发生在 onEnable 之前，此时由服务器报告依赖加载失败，本插件无法拦截这个加载前阶段。

代码级依赖适配位于 com.cloudxmc.unbreakable.lib。无需 SQLite，不访问数据库。LuckPerms 通过 Bukkit Player.hasPermission 集成，无需直接链接 LP/Vault/PAPI API。Vault 与 PlaceholderAPI 为 softdepend 预留，当前没有经济/占位符需求，未注册服务或扩展。templates/ 下提供后续接入骨架，不打包执行；接入时把真实 API 设置为 provided，缺插件直接跳过。
