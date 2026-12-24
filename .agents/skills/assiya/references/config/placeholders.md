# PlaceholderAPI 变量

| 范围 | 写法 | 示例 |
| --- | --- | --- |
| 玩家合计 | `%assiya_attr_<属性>_<字段>[_默认值]%` | `%assiya_attr_physical-attack_total_0%` |
| 装备 | `%assiya_equipment_<槽位>_<属性>_<字段>[_默认值]%` | `%assiya_equipment_main-hand_攻击力_value%` |
| 指定来源 | `%assiya_source_<来源>_<属性>_<字段>[_默认值]%` | `%assiya_source_demo-buff_crit_total_0%` |
| 正在战斗 | `%assiya_in-combat%` | 返回 `true` 或 `false` |

- 属性填索引 ID 或读取名. 字段填该读取组的 `captures` 或 `placeholders` 键. 例如 `default` 的 `value` 是固定部分, `rate` 是加成比例 (50% 对应 0.5), `total` 才是最终值. 缺属性或读到空值时可指定默认值, 不需要时连同前面的下划线一起省略.
- 装备槽位不区分大小写: `main-hand`, `off-hand`, `head`, `chest`, `legs`, `feet`. 命令中的装备来源则为 `assiya:equipment:` 后接 `main_hand`, `off_hand`, `head`, `chest`, `legs` 或 `feet`. 默认属性来源是 `assiya:default-attributes`.
- 来源用区分大小写的完整 ID. 在 PAPI 中用 `\_` 转义来源内的下划线. 例如在 YAML 中使用单引号保留反斜杠: `'%assiya_source_buff\_1_crit_total_0%'`. 在 `source info` 命令中仍输入 `buff_1`.

用 `/assiya source list Steve` 确认来源名, 再用 `/assiya source info Steve demo-buff` 对照单源数值. 字段含义见[读取组](readers.md).
