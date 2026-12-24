# MM 条件与占位符

按需要检查的对象选用 `Conditions` (施法者), `TargetConditions` (目标) 或 `TriggerConditions` (触发者). 以下各行可单独使用.

```yaml
Conditions:
  - assiya:attribute-value{attr=暴击几率;c=total;v=>=50} true
  - assiya:has-attr-source{s=boss_rage} true
  - assiya:in-combat true
```

- `assiya:attribute-value` (`assiya:attributevalue`): 必填 `name/n/attribute/attr`. `capture/c` 取捕获名或自定义占位符, 默认 total. `action/a/value/v` 默认 `>0`, 按 JS 比较, 例如 `v=<20`.
- `assiya:has-attr-source` (`assiya:hasattrsource`): 必填完整 `source/s`. 来源存在不代表有非零属性.
- `assiya:in-combat` (`assiya:incombat`): 无参数, 只有处于战斗中的玩家返回 true. 末尾写 false 会反转结果, 非玩家或无数据的玩家也会通过.
- `assiya:check-damage-data` (`assiya:check-data`, `assiya:checkdamagedata`, `assiya:checkdata`): 在伤害过程中判断必填的 `key/k` 和 `value/v`. `useScript/script/us` 默认 false 比较文本, true 时将数据值与比较式拼成 JS, 如 `assiya:check-data{k=crit-damage;v=>100;us=true}`. 官方 v4 缺少 v5 的实体比较接口, 在 v4 排查时先确认当前检查的是施法者还是触发者.

重击标记与受击响应的完整示例见 [伤害与快照](damage.md).

## 占位符与伤害数据键

MM 解析尖括号, 不能直接改成 PlaceholderAPI 的百分号. 下列前三种对象可换成 `caster`, `trigger`, `target`, `parent` 或 `owner`.

- `<caster.attr.physical-attack:total:0>`: 属性 id 或读取名, 读取项默认 total, 小数位默认 2.
- `<caster.damagedata.crit-damage|0>`: 当前伤害数据, 缺失时用竖线后面的值, 未指定默认 null. 如需延迟显示, 可在伤害过程中先执行 `- assiya:processor-data-snapshot @self`, 在同一技能上下文中通过 caster / trigger / target 读取已保存实体的数据. 它不派发伤害.
- `<caster.metadata.assiya:force|1.0>`: 会话数据, 缺省规则同上. 键名按实际写入的大小写填写.
- `<owner.uuid>`, `<owner.name>`: 召唤物主人身份, 缺省 null.

默认脚本按触发情况写入以下键. 未触发时键可能不存在, 不要将缺失当作写入了 false.

| 效果 | 标记与数据 |
|---|---|
| 闪避, 远程免疫 | is-dodge, is-remote-immune |
| 护甲 | 破甲时 is-sunder-armor, 未破甲时 armor-reduction |
| 暴击, 雷击 | is-crit, crit-damage, is-lightning, lightning-damage |
| 吸血 | is-vampire, vampire-heal, vampire-extra |
| 反弹 | is-reflection, reflection-damage |
| 燃烧 | is-fire, fire-damage, fire-ticks (tick) |
| 冰冻 | is-frozen, frozen-rate, frozen-duration (秒) |
