# 概率和公式怎么写

以下片段放在暴击属性的 onAttack 方法内. 沿用[攻防示例](frost.md)的导入, 从 processor 取得 attacker, target 和 damage 并判空后再使用. 已启用默认暴击时不要重复注册.

```groovy
double chance = attacker.getValue(attribute.id, 'total', 0.0d)
chance -= target.getValue('crit-resist', 'total', 0.0d)
if (chance <= 0.0d || !ScriptTools.chance(chance)) return
double dodge = target.getValue('crit-dodge', 'total', 0.0d)
if (dodge > 0.0d && ScriptTools.chance(dodge)) return

double extra = processor.formula('crit') { Map<String, Object> vars ->
    vars.put('damage', damage.totalDamage)
    vars.put('rate', attacker.getValue('crit-rate', 'total', 0.0d))
    vars.put('resist', target.getValue('crit-damage-resist', 'total', 0.0d))
}
damage.addDamage('crit', extra)
```

分步加减, 避免在二元运算符前换行. `ScriptTools.chance(25.0d)` 表示 25%. 当前比较为 `random() <= target / 100`. 若要求零概率绝不触发, 如上先排除非正值. 第二次判定是独立的暴击闪避, 同样先检查是否大于 0. 仅需随机数时用 `ScriptTools.random()` 或 `ScriptTools.random(1.0d, 5.0d)`, 分别取 [0, 1) 或 [1, 5).

默认公式 `crit: 'max(0, <damage> * (<rate> - <resist>) / 100)'` 返回额外伤害. 在公式旁注明每个变量对应哪一方和哪种数值. 脚本用闭包提供的 Map 绑定不带尖括号的键. 若当时总伤害为 80, 倍率 50, 暴伤抵抗 20, 追加 24 后为 104. 暴击抵抗影响是否触发, 暴伤抵抗影响追加量.

消息要显示本次追加量就捕获 `extra`, 要显示后续属性处理后的总数就在回调中读取 `damage.totalDamage`. 传给 `ScriptTools.sendCombatMessage` 的数值先用 `StringUtils.format(extra, 2)` 格式化, 不依赖消息工具控制小数位.
