# 属性更新时触发

装备属性刷新、临时属性源到期，以及调用 `AssiyaAPI.addAttribute` 并指定 `triggerEvent = true` 时，都会触发 `update`。即使添加临时属性源时没有触发更新，到期移除时也会触发。例如临时生命上限加成到期后，脚本可以立即安排清理，无需玩家再次换装。

## 修改来源与应用效果

在 `onUpdate` 中通过 `processor.context` 修改本轮属性源，后面的脚本就能读到改动。这里再次调用会触发更新的 `addAttribute` 可能导致递归触发。

调整生命上限、移速等实体效果时，先用 `CallbackComponent` 登记回调，再在回调里调用 `processor.getValue(...)` 取得本轮生效值。不要提前把草稿里的数值保存给回调使用。例如脚本尝试删除生命加成，但其他插件否决了删除，回调读取时仍会算入这份加成。

只有本轮属性成功发布后，登记的回调才会执行。整轮更新被取消或提交失败时，回调会被丢弃。回调已经不能修改本轮结果。临时来源到期时玩家可能已离线，操作实体前请检查 `processor.session.owner`，并通过 `processor.launch` 在实体所属线程执行。详见[处理器与组件](../dev/misc-api/handler.md#内置处理器)。

## 根据力量增加物理伤害

下面以“每点力量增加 2 点物理伤害”为例：

```yaml
strength:
  names: ['力量']
  reader: default
  handler: 'attribute/strength'
  triggers:
    update:
      always-run: true
```

```groovy :line-numbers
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

    private static final String SOURCE_ID = 'derived:strength'

    static void onUpdate(Attribute attribute, UpdateProcessor processor) {
        AttributeUpdateContext context = processor.context
        double strength = processor.getValue(attribute.id, 'total', 0.0d)

        // 不再满足加成条件时, 移除之前生成的属性源
        if (strength <= 0.0d) {
            context.remove(SOURCE_ID)
            return
        }

        AttributeParsedSource parsed = AssiyaAPI.parse(
                Arrays.asList("物理伤害: ${strength * 2.0d}")
        )
        // 本例文本不含条件, 无需取得实体判断条件
        Map<String, AttributeValue<?>> attributes = parsed.resolve(new boolean[0])

        if (context.get(SOURCE_ID) == null) {
            // 来源不存在时, 提交一份新的属性源
            context.submit(new AttributeSourcePatch(
                    SOURCE_ID,
                    0,
                    AttributeSourceLifecycle.Stable,
                    attributes
            ))
        } else {
            // 来源已存在时, 替换它的属性内容并保留原有优先级与生命周期
            context.modify(SOURCE_ID, attributes, null, false, null)
        }
    }
}
```

## 加成类属性的清理

既然有加成逻辑，就要做没有属性之后的清理逻辑。但既然没有属性了，属性该如何触发？

很简单，像力量属性一样，将 `update` 触发器的 `always-run` 选项打开：

```yaml
strength:
  names: ['力量']
  reader: default
  handler: 'attribute/strength'
  // [!code focus:3]
  triggers:
    update:
      always-run: true
```

打开该选项后，即使玩家身上没有力量属性，也能触发这段脚本逻辑，就能借此实现清理逻辑了。

记得判断属性值哦。
