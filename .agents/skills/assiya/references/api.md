# Bukkit 插件二次开发

给现有插件接入 Assiya 时, 用与服务器版本一致的 Assiya API 作为编译依赖, 运行时由服务器加载 Assiya. 必需依赖的 Bukkit 插件可在 plugin.yml 声明 `depend: [Assiya]`. 沿用目标插件的构建与调度方式. 下面以 Kotlin 为主, `AssiyaAPI` 可在 Java 中静态调用. 注册表示例涉及 `internal.registry`, 升级时核对目标版本签名.

只打开当前任务对应的一页. 新增属性规则通常优先用[配置](configuration.md)和[脚本](scripting.md).

- [属性源与会话](api/sources.md): 解析文本, 增删加成, 刷新装备, 处理退出和重登.
- [快照与伤害](api/damage.md): 推算换装结果, 结算伤害或治疗, 扩展处理器和切换线程.
- [技能状态](api/state.md): 限制冷却, 累计层数, 管理战斗状态.
- [实体任务](api/tasks.md): 延迟或周期执行, 取消与清理, Paper 和 Folia 调度.
- [原版属性](api/vanilla.md): 查询原版属性, 调整生命上限, 替换或移除修饰器.
- [代码注册](api/registration.md): 批量注册读取组, 条件和属性, 自定义值与合并规则.
- [物品读取](api/items.md): 用 ItemReader 支持新的物品格式.
- [自定义触发器](api/triggers.md): 注册, 绑定脚本, 发布与注销.

## 编译依赖

已有本地依赖时直接沿用. 使用 JitPack 时, Gradle Kotlin DSL 示例中的 `assiya-v0.0.4` 是发布标签示例, 替换为与目标服匹配的实际标签. Maven 用同一坐标和 `provided` 作用域. 不把 Assiya 打入附属插件.

```kotlin
repositories {
    maven("https://jitpack.io")
}

dependencies {
    compileOnly("com.github.MkbaKa:Assiya:assiya-v0.0.4") {
        isTransitive = false
    }
}
```
