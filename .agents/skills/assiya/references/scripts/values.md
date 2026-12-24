# 组件和取值

Processor 表示一次处理过程. Groovy 通过 `processor.get(组件名.@Key)` 取得当前实例提供的能力, 缺失时返回 null. 不同入口装配的组件不同. 依赖某个组件时先判空, 只有附加操作才用 `?.` 跳过. 普通组件的包是 `github.mkbaka.assiya.platform.bukkit.api.handler.component`. 属性的 `OptionsComponent` 位于 `github.mkbaka.assiya.platform.bukkit.api.attribute.component`, 不从 processor 上取.

| 需要的信息 | 组件及使用方法 |
|---|---|
| 触发方 | `TriggerComponent` 提供 `entity` 和 `snapshot`. `trigger.getValue(attribute.id, 'total', 0.0d)` 读当前属性, 第三个参数是缺值默认值 |
| 目标 | 查 `TargetComponent.@Key`. `TargetDefaultComponent` 用于已知目标, `TargetLazyComponent` 允许稍后绑定, 需要实体时也检查 `target.entity`. 防御脚本用 `target.getValue(...)` |
| Bukkit 普通伤害事件 | `TriggerByEventComponent.event` 是 `EntityDamageByEntityEvent`. 无此组件不能据此判定没有伤害 |
| 远程攻击 | `ProjectileComponent.shooter` 是发射者的 `TriggerComponent`. 用 `shooter.entity` 找发射者, 用主触发方读箭携带的值 |
| 击杀 | `TriggerByKillComponent` 携带死亡事件和 `reviveHealth`. 主触发方是击杀者 |
| MythicMobs 技能 | 技能来源组件有 v4 和 v5 两个实现. 当前类名 `TriggerBySkillComponent`, 有的组件清单称 `TriggerByMythicSkillComponent`. 不要按清单名称直接导入, 也不要混用两个版本. 技能用法见 [MythicMobs](../mythicmobs.md) |
| 治疗 | 已注册 `heal` 时, 在 `onHeal(Attribute attribute, BukkitProcessor processor)` 里用 `processor.get(HealMultipleComponent.@Key)?.addHeal(attribute.id, amount)` 追加本次恢复量. 不要递归发起新的治疗 |

`total` 是默认读取组定义的计算结果, 不是所有读取组都有的字段. 自定义读取组先核对 `captures` 与 `placeholders`. 默认远程处理在发射时把发射者快照交给抛射物, 在命中时另取发射者快照. 射出后换弓会让两者含义不同. 蓄力信息来自射弓事件, 缺失时默认 1.0.

防御方法也不交换攻防双方. 从持有方用 `attribute.id` 读自身属性, 读取其他属性才写明确的 ID. 例如目标没有暴击抵抗时, `target.getValue('crit-resist', 'total', 0.0d)` 返回 0. 直接用当前组件即可, 无需另取快照.
