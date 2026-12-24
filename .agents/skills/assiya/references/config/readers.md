# 读取组: 先提取, 再合并和计算

`plugins/Assiya/reader/` 下的顶层 ID 对应属性或条件的 `reader`. `captures` 声明捕获名和合并方式, `patterns` 按顺序匹配, `placeholders` 基于捕获值算出脚本和 PAPI 可读取的字段.

| 读取组 | 输入与输出 |
| --- | --- |
| `default` | `攻击力: 100 (+50)` 读入 `value` 和 `valueAddition`, `10-20` 读入 `min/max`. `10 (+20)%` 读入 `percent` 和 `percentAddition`, `10-20%` 读入 `percentMin/percentMax`. `攻击力*2` 的 `mul` 相乘, 初值 1, 其余捕获值分别相加 |
| `percent` | `暴击几率: 25%` 和 `暴击几率: 25` 都是 `value=25`. 支持固定, 括号追加和范围, 百分号可省. 只有 `value`, `valueAddition`, `min`, `max` 四项相加型捕获, `total=valueRandom` |
| `roman` | `力量: IV` 或 `IV 力量` 读作 `value=4`, 转换表见 `config.yml` 的 `formats.roman`. 需先定义使用它的属性 |
| `text` | `职业: 战士/法师` 从名字后读取非空文本, `value` 取最后一个. 与 `roman` 一样默认查 `value`, 不预设 `total` |

`default` 和 `percent` 的数值也可前置, 如 `50% 攻击力`. `default` 的计算如下. 只写 `攻击力: 50%` 时若所有来源都没有基础值, 结果仍是 0.

```text
random = random(min, max)
percentRandom = random(percentMin, percentMax)
valueRandom = value + valueAddition + random
rate = (percent + percentAddition + percentRandom) / 100
total = valueRandom * (1 + rate) * mul
```

只改格式就往已有 `patterns` 里加规则. 例如支持 `攻击力: 10~20`, 在普通数值规则之前插入 `- '{name}[\s:\uFF1A]*<min>\s*~\s*<max>'`. YAML 用单引号保留正则反斜杠. `{name}` 取读取名, `<min>` 等引用已声明的捕获组. 同一正则不能两次使用同名捕获. 首条匹配后停止, 百分比范围应先于普通范围, 普通数值放最后. 改共享组会影响所有引用者.

若只给一个属性增加新格式和算法, 可独立定义 `reader/points.yml`, 再把目标属性的 `reader` 指向 `points`. 假设读取名为积分, `积分: 8点` 和 `积分: 5点` 合并后只取 8:

```yaml
points:
  captures:
    value: {op: max, format: decimal}
  patterns:
    - '{name}[\s:\uFF1A]*<value>\s*点'
  placeholders:
    total: '<value>'
```

`value: add` 等价于 `value: {op: add, format: decimal}`. `decimal` 接受带符号整数或小数. 数值用 `add`, `multiply`, `max`, `min`. 文本配 `format: text`, 按来源优先级从小到大合并, `last` 后值覆盖, `skip` 保留先值, `append` 依次拼接.
