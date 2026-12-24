# 定义属性与触发

路径相对 `plugins/Assiya/`. 先查 `attribute/` 及其子目录, 已有 ID 就地修改. 例如在 `attribute/extra-damage.yml` 新增一条仅读数属性:

```yaml
extra-damage:
  names: ['附加伤害', '额外伤害']
  reader: default
```

顶层键是唯一 ID. `names` 可用字符串或列表. 没有 `reader` 就不能从文本或 NBT 读取. 重载后手持带 `附加伤害: 10` 的武器, 面板应显示 `value=10` 和 `total=10`. 要让它增加伤害, 需先提供实现 `onAttack` 的 `scripts/attribute/fight/extra-damage.groovy`, 在其中取攻击方 `attribute.id` 的 `total`, 用该 ID 加到本次伤害, 再在同一属性下补入:

```yaml
  handler: attribute/fight/extra-damage
  priority: 130
  triggers: attack
```

- `handler` 相对 `scripts/`, 省略 `.groovy` 或 `.js`. 有触发器就要有对应处理脚本. `triggers` 可以是单名, 共用配置的 `[attack, kill]`, 或映射如 `{attack: {priority: 130}, kill: {priority: 200, handler: attribute/kill-example}}`. 映射中未写的字段继承外层, 每个示例路径都需有实际脚本.
- `priority` 默认 0, 小的先执行. 130 排在物理攻击 100 和物理防御 200 之间, 但物理防御只扣 `physical-attack`, 不会扣 `extra-damage`. 来源优先级另外决定数据合并顺序.
- `timer` 必填 `period` (tick). `always-run` 默认 `false`, 设为 `true` 可在触发者已失去属性时继续调用脚本. 对 `update` 常驻加成, 脚本还要在缺值时移除旧加成.
- `options` 是脚本参数表. 战斗消息用 `options.attacker` 和 `options.entity` 时, 脚本需调用对应消息工具, 提供模板用到的额外变量. 若显示最终总伤害, 在结算回调里取值.

需要编写处理脚本时见[属性脚本](../scripting.md), 自定义增伤算式见[公式](formulas.md).
