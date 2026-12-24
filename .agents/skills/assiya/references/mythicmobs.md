# MythicMobs 怪物属性与技能

Assiya 可接入 MythicMobs (MM) v4 / v5. 先确认服务器安装的版本和启动日志中两者的加载情况. 怪物定义放在 `plugins/MythicMobs/Mobs/*.yml`, 命名技能放在 `plugins/MythicMobs/Skills/*.yml`. 合并到现有怪物时保留原列表, 不重复声明同一层的 `Skills`.

按任务只读相关页:

- [怪物成长与属性源](mm/attributes.md): 出生属性, 等级公式, 限时增益, 移除和继承.
- [伤害与快照](mm/damage.md): 单次伤害, 重击标记与受击响应, 多段派发, 无敌帧与击退.
- [条件与占位符](mm/conditions.md): 属性值, 来源和战斗状态判断, 伤害数据键, 延迟读取与主人信息.
