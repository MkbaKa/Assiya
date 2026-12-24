# 给物品加条件

以下各行写入物品 Lore. 文件路径相对 `plugins/Assiya/`.

```text
等级需求: 5
装备槽位: 主手/副手
攻击力: 100
真实伤害: 20 等级需求: 10
暴击几率: 25% 职业: 战士/法师
```

没有属性的条件行限制整件物品, 同行有属性时只限制该行. 8 级战士手持时有攻击力和暴击几率, 没有真实伤害. 4 级时整件都不给. 若条件意外限制整件, 先确认同行的属性名与格式能被识别.

默认 `condition/example.yml` 中每条条件都必填 `names` 列表, `reader` 和 `handler`, 可用 `options` 给脚本传参数. 无需触发器或优先级.

- `level-require`: 等级需求 / Lv., `default`, `condition/level-require`. `等级需求: 10` 为原版经验等级至少 10, `等级需求: 10-20` 限区间. 非玩家默认通过.
- `permission`: 权限需求 / 职业, `text`, `condition/permission`. `职业: 战士/法师` 查的是权限节点, 有任意一个即可.
- `equipment-slot`: 装备槽位 / 装备类型, `text`, `condition/equipment-slot`. 多个候选用 `/` 分开, 双持表示任一手. 例如要让胸甲也能写成 `装备槽位: 胸甲`, 在原配置里保留衣服别名并追加胸甲:

```yaml
equipment-slot:
  names: ['装备槽位', '装备类型']
  reader: text
  handler: condition/equipment-slot
  options:
    MAIN_HAND: ['主手', '双持']
    OFF_HAND: ['副手', '双持']
    HEAD: ['头盔']
    CHEST: ['衣服', '胸甲']
    LEGS: ['裤子']
    FEET: ['鞋子']
```

新条件的脚本实现 `static boolean check(Condition condition, Entity entity, ConditionContextImpl context)`. 用 `context.capture('value')` 等读取绑定的捕获组, 返回 `true` 放行, `false` 排除受限部分. 先明确非玩家是否通过, 等级区间还要读 `min` 和 `max`.

例如按玩家名限制装备. 在 `condition/owner.yml` 中定义:

```yaml
owner-only:
  names: ['专属玩家']
  reader: text
  handler: condition/owner-only
```

在 `scripts/condition/owner-only.groovy` 中按玩家名精确匹配:

```groovy
package scripts.condition

import github.mkbaka.assiya.platform.bukkit.api.condition.Condition
import github.mkbaka.assiya.platform.bukkit.api.condition.ConditionContextImpl
import groovy.transform.CompileStatic
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

@CompileStatic
static boolean check(Condition condition, Entity entity, ConditionContextImpl context) {
    return entity instanceof Player && entity.name == context.capture('value')
}
```

将 `专属玩家: Steve` 单独写一行. Steve 装备后应获得属性, 其他玩家装备后不应获得. 这个示例按名称而非 UUID 判断, 玩家改名后不会自动跟随.
