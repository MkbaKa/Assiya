# 普通伤害如何结算

默认事件脚本跳过已取消的事件, `CUSTOM` 伤害, 非生物受击者以及正在处理的 DamageMeta 重入. 普通近战要求攻击者为生物, 抛射物要求生物发射者. 伤害序列执行完后运行回调, 然后把取消状态或总伤害写回事件. 因此回调里的总数是 Assiya 此时算出的值, 其他插件仍可能改变最终扣血.

每条 `DamageComponent` 包含一个伤害 ID 和数值. 在普通伤害中通过 `DamageMultipleComponent` 管理这些条目:

| 操作 | 结果 |
|---|---|
| `getDamage(id)` | 条目不存在时为 null, 与数值为 0 不同 |
| `setDamage(id, value)` | 新建或覆盖该项 |
| `addDamage(id, value)` | 在该项上累加, 未创建时从 0 开始 |
| `takeDamage(id, value)` | 扣减该项, 最低 0. 只想影响已有条目时先检查存在性 |
| `totalDamage` | 各项相加后取不小于 0 的值 |
| `clear()` | 清空所有条目, 包括 `vanilla`. 后续脚本仍可新增条目 |

例如只计物理伤害 100 (优先级 100), 物防 50 (200) 和真实伤害 25 (340), 合计 75. 默认物防扣 `physical-attack`, 不会扣 `real-attack`. 普通事件还会初始化 `vanilla` 项, 按服内配置取事件的 `finalDamage` 或 0. 对账时把它单独列出来.

属性 ID 决定哪个属性执行, 伤害 ID 决定修改哪一项. `setDamage` 和 `addDamage` 允许负数. 例如一项 10, 另一项 -3, 总和为 7. `takeDamage` 对不存在的项扣正数会创建值为 0 的项. 若要阻止整次命中, 用[过程取消](callbacks.md), 清空伤害不能阻止后续追加.
