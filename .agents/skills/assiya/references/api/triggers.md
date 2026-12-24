# 新触发器需要注册, 绑定与发布

1. 在引用它的属性加载前注册. 例如在 `scripts/handler/trigger/trial.groovy` 的 onEnable 中执行下方注册, 保存登记对象, onDisable 时仅注销自己的登记.
2. 在属性配置填 `triggers: trial`, handler 指向定义 `static void onTrial(Attribute attribute, BukkitProcessor processor)` 的脚本. 下例按触发者是否具有该属性筛选, 因此发布者应提供 TriggerComponent.
3. 导入 `github.mkbaka.assiya.platform.bukkit.internal.registry.HandlerRegistry`, 在业务处理器的 process 中调用 Kotlin `HandlerRegistry.publish("trial", this)`. 发布键是 indexId, 同索引按 priority 升序执行. 例如 attack 与 defense 共用 damage 索引. 默认 heal 已由 HealProcessor 发布, 不要重复注册.

```groovy
package scripts.handler.trigger

import github.mkbaka.assiya.platform.bukkit.api.attribute.trigger.Trigger
import github.mkbaka.assiya.platform.bukkit.api.handler.BukkitProcessor
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TriggerComponent
import github.mkbaka.assiya.platform.bukkit.internal.registry.TriggerRegistry
import groovy.transform.CompileStatic

@CompileStatic
class Trial {
    private TriggerRegistry.TriggerType registration

    void onEnable() {
        TriggerRegistry.INSTANCE.register(new Trigger.Base('trial', 'onTrial', 'trial')) {
            BukkitProcessor processor, String id ->
                return processor.get(TriggerComponent.@Key)?.hasAttribute(id) ?: false
        }
        registration = TriggerRegistry.INSTANCE.get('trial')
    }

    void onDisable() {
        if (registration == null) return
        TriggerRegistry.INSTANCE.unregister('trial', registration)
        registration = null
    }
}
```
