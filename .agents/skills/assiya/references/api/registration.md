# 用代码注册读取组, 条件与属性

以下示例同时注册三者. `试炼等级: 5` 要求玩家至少 5 级, `试炼打击: 12` 提供攻击加值. 示例条件对非玩家放行. 注册只定义规则, 仍需把文本放入装备或提交为来源.

```kotlin
import github.mkbaka.assiya.common.operation.NumberOperations
import github.mkbaka.assiya.platform.bukkit.api.attribute.SimpleAttribute
import github.mkbaka.assiya.platform.bukkit.api.attribute.component.HandlerComponent
import github.mkbaka.assiya.platform.bukkit.api.attribute.component.ReaderComponent
import github.mkbaka.assiya.platform.bukkit.api.attribute.trigger.SimpleTriggerSettings
import github.mkbaka.assiya.platform.bukkit.api.attribute.trigger.TriggerHandler
import github.mkbaka.assiya.platform.bukkit.api.condition.SimpleCondition
import github.mkbaka.assiya.platform.bukkit.api.handler.component.DamageMultipleComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TriggerComponent
import github.mkbaka.assiya.platform.bukkit.api.reader.SimpleReader
import github.mkbaka.assiya.platform.bukkit.internal.registry.AttributeRegistration
import github.mkbaka.assiya.platform.bukkit.internal.registry.TriggerRegistry
import org.bukkit.entity.Player

fun registerTrial() {
    val readerId = "example-number"
    val id = "example-strike"
    AttributeRegistration.batch {
        SimpleReader(readerId) { b ->
            b.capture("value", NumberOperations.Add)
            b.pattern("""{name}[\s:]*<value>""")
            b.placeholder("total") { status -> status["value"] as? Double ?: 0.0 }
        }.register()
        SimpleCondition("example-level", { b ->
            b += ReaderComponent(readerId, listOf("试炼等级"))
        }) { entity, context ->
            val level = context.capture<Double>("value") ?: return@SimpleCondition false
            entity !is Player || entity.level.toDouble() >= level
        }.register()
        SimpleAttribute(id) { b ->
            b += ReaderComponent(readerId, listOf("试炼打击"))
            b += HandlerComponent(
                TriggerRegistry.ATTACK to TriggerHandler(
                    settings = SimpleTriggerSettings(priority = 100)
                ) { processor ->
                    val attacker = processor[TriggerComponent] ?: return@TriggerHandler
                    val value = attacker.getValue(id, "total") ?: 0.0
                    processor[DamageMultipleComponent]?.addDamage(id, value)
                }
            )
        }.register()
    }
}
```

每种注册表内 id 唯一. 先注册 reader 再注册引用方, batch 结束统一建索引. 属性构建器可加入 `OptionsComponent("extra-damage" to false)` 供脚本读取. 需要文本时改用 `b.capture("text", TextOperations.Override, Value.Text)` 与 `<text>`, 只保留最后的文本, 不定义数值 placeholder. 自定义值实现 `github.mkbaka.assiya.common.base.Value<T>` 的 regex, defaultValue 和 parse, 再用 `github.mkbaka.assiya.common.operation.Operation<T>.merge(current, incoming)` 定义合并方式. 配置也要使用该格式时注册到 ValueRegistry.
