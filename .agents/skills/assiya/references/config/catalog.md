# 选已有属性

Lore 和命令用读取名, NBT 和脚本用索引 ID. 下表数字是默认触发优先级. 右栏属性由相关脚本读取, 例如只有暴伤倍率不会触发暴击. 以服内实际配置为准.

| 触发 | 读取名, ID 与效果 | 配套读数 |
| --- | --- | --- |
| 受击 0 | 闪避几率 `dodge`, 成功免疫本次伤害 | 命中几率 `hit` 降低闪避 |
| 受击 10 | 远程免疫 / 箭伤免疫率 `remote-immune` | 仅远程 |
| 攻击 100 | 物理伤害 / 攻击力 `physical-attack` | 受击 200 物理防御 / 防御力 `physical-defense`, 最低扣到 0 |
| 攻击 110 | PVP伤害 `pvp-attack`, 目标为玩家 | 受击 210 PVP防御 `pvp-defense` |
| 攻击 120 | PVE伤害 `pve-attack`, 目标为非玩家 | 受击 220 PVE防御 `pve-defense` |
| 攻击 150 | 雷击几率 `lightning` | 雷击伤害 `lightning-damage` |
| 攻击 160 | 吸血几率 `vampire` | 吸血倍率 `vampire-rate` 按伤害回血, 吸血抵抗 `vampire-resist` 降低几率, 吸血闪避 `vampire-dodge` 可使吸血无效 |
| 受击 250 | 护甲 / 护甲值 `armor` | 破甲几率 `sunder-armor` 可跳过护甲, 护甲穿透 `see-through` 降低公式中的护甲 |
| 攻击 300 | 暴击几率 `crit` | 暴伤倍率 `crit-rate`, 暴击抵抗 `crit-resist` 降低几率, 暴击闪避 `crit-dodge` 可使暴击无效, 暴伤抵抗 `crit-damage-resist` 降低倍率 |
| 受击 310 | 反弹几率 `reflection` | 反弹倍率 `reflection-rate` 按当前总伤害计算 |
| 攻击 320 | 燃烧几率 `fire`, 点燃是特效 | 燃烧伤害 `fire-damage`, 燃烧时间 `fire-time` 在 3 秒上追加 |
| 攻击 330 | 冰冻几率 `frozen`, 降低移速 | 冰冻强度 `frozen-intensity` 为减速百分比, 冰冻时间 `frozen-time` 在 3 秒上追加 |
| 攻击 340 | 真实伤害 `real-attack` | 默认防御不减免 |
| 更新 60 | 攻击距离 / 攻击范围 `attack-range` | 1.20.5+ 玩家, 先核对本服版本和脚本 |
| 更新 100 | 生命上限 / 生命力 `max-health` | 卸装需清理 |
| 更新 110 | 移动速度 / 移速加成 `moving` | `移动速度: 10` 表示快 10% |
| 定时 100 | 生命恢复 `health-regain` | 默认每秒, 战斗中不恢复 |
| 治疗 100 | 额外恢复值 `health-regain-addition` | 核对本服是否有 `heal` 触发配置 |

物品可直接使用表中的读取名, 如 `攻击力: 100`. 限制穿戴见[条件](conditions.md), 核对伤害结算见[默认战斗计算](../combat.md).
