# 调公式前确认返回值

`plugins/Assiya/formula/` 下用顶层 ID 对应脚本调用的公式名. `<变量>` 由调用脚本提供, 新建同名属性不会自动传参. 支持 `+ - * / % ^`, 一元负号, 括号, `max(a, b)`, `min(a, b)` 和 `random(from, to)` (含下限不含上限的浮点数).

```yaml
armor: 'max(0, <damage> * (<armor> - <penetration>) / 100)'
crit: 'max(0, <damage> * (<rate> - <resist>) / 100)'
```

`armor` 返回要扣掉的伤害. 当前伤害 200, 护甲 60, 穿透 15 时减 90, 剩 110. 若要最高减免 80%, 将其改为 `'<damage> * min(0.8, max(0, <armor> - <penetration>) / 100)'`. `crit` 返回额外伤害. 当前伤害 200, 暴伤倍率 80, 暴伤抵抗 20 时额外加 120, 合计 320.

自定义增伤可写 `extra-damage: '<base> * (1 + <bonus> / 100)'`. 对应脚本调用 `processor.formula('extra-damage')` 时传入 `base` 和 `bonus`, 将公式结果作为本条伤害加入一次. 若倍率用 `default` 读取组的 `total` 提供, 20 个百分点应写 `附加伤害倍率: 20`.

核对默认脚本的调用时机与伤害构成见[默认战斗计算](../combat.md).
