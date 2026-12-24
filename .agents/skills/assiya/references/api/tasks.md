# 在实体上按 tick 执行任务

启用时注册一次行为. 每次启动传入本次参数, 相同实体和 key 会替换旧实例. 下例在第 20 tick 后开始, 每隔 20 tick 治疗一次, 共 3 次.

```kotlin
import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import github.mkbaka.assiya.platform.bukkit.api.EntityTaskAPI
import org.bukkit.entity.LivingEntity

fun registerRegen() {
    EntityTaskAPI.registerTask("example:regen", task = { entity, params ->
        val amount = params["amount"] as? Double ?: return@registerTask
        if (entity is LivingEntity) AssiyaAPI.heal(entity, amount)
    })
}

fun startRegen(owner: LivingEntity) = EntityTaskAPI.runTaskKt(owner, "example:regen") {
    key = "example:regen"
    delay = 20
    period = 20
    count = 3
    params = mapOf<String, Any>("amount" to 2.0)
}
```

Java 用 `runTask(owner, taskId, builder)` 和 Consumer. 默认 key 为 null, delay 和 period 为 0, count 为 1, params 为空. count 为 null 或非正时不执行. 每轮完成后才等待 period, 非正则连续执行. 默认在实体线程执行, Folia 使用区域 tick. `async = true` 用后台线程和全局 tick, 不直接操作实体.

返回的任务可 `cancel()`, 或 `EntityTaskAPI.cancelTask(owner, key)` (owner 也可用 UUID). 取消不会中断已开始的回调. 注册时可传 `onTerminate`, 主动取消, 异常, 退出和移出世界会终止任务, **自然结束和同 key 替换不调用清理**. Paper 在终止线程清理, Folia 可能延后到实体线程或关闭时, 新任务不会撤销旧清理. 清理应只处理本实例持有的资源. 正常停服时在关闭线程完成剩余清理, 每实例最多一次, 不依赖新调度或区块加载.
