# 刷新时派生属性: 每点力量增加 2 点物理伤害

`attribute/strength.yml`:

```yaml
strength:
  names: ['力量']
  reader: default
  handler: attribute/strength
  triggers:
    update:
      always-run: true
```

`scripts/attribute/strength.groovy` (要求服内仍能识别 `物理伤害`):

```groovy
package scripts.attribute

import github.mkbaka.assiya.common.engine.AttributeUpdateContext
import github.mkbaka.assiya.common.parser.AttributeParsedSource
import github.mkbaka.assiya.common.source.AttributeSourceLifecycle
import github.mkbaka.assiya.common.source.AttributeSourcePatch
import github.mkbaka.assiya.common.source.AttributeValue
import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import github.mkbaka.assiya.platform.bukkit.api.attribute.Attribute
import github.mkbaka.assiya.platform.bukkit.api.handler.processor.UpdateProcessor
import groovy.transform.CompileStatic

@CompileStatic
class Strength {
    private static final String SOURCE = 'derived:strength'

    static void onUpdate(Attribute attribute, UpdateProcessor processor) {
        AttributeUpdateContext context = processor.context
        double strength = processor.getValue(attribute.id, 'total', 0.0d)
        if (strength <= 0.0d) {
            context.remove(SOURCE)
            return
        }
        String line = '物理伤害: ' + (strength * 2.0d)
        AttributeParsedSource parsed = AssiyaAPI.parse(Arrays.asList(line))
        Map<String, AttributeValue<?>> values = parsed.resolve(new boolean[0])
        if (context.get(SOURCE) == null) {
            context.submit(new AttributeSourcePatch(SOURCE, 0, AttributeSourceLifecycle.Stable, values))
        } else {
            context.modify(SOURCE, values, null, false, null)
        }
    }
}
```

默认 `update` 监听 `AttributeUpdateEvent.Pre`. 在本轮上下文提交或替换同一来源, 不要在这里再调会触发更新事件的 `addAttribute`, 否则会递归. 只有无条件文本才能像示例这样传空条件数组. 对照 `力量: 5`, 重复刷新, 换成 3, 再卸下: 派生来源的物理伤害应依次为 10, 10, 6, 消失. 若改的是原版修饰器, 同样用固定标识成对添加和移除, 见 [API](../api.md).
