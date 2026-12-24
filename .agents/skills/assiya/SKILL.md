---
name: assiya
description: 为 Minecraft 服务器配置和排查 Assiya 属性系统. 当用户要写装备 Lore 或 NBT, 设计属性与条件, 编写 Groovy 触发脚本, 查询属性来源, 接入 PAPI 或 MythicMobs, 从 AttributePlus 迁移或调用 Assiya API 时使用.
---

# Assiya 服主与扩展开发指南

先判断用户要改变的是物品上的文字, 读出的值, 还是这个值产生的游戏效果. 如果只是给剑加已有的攻击力, 改物品即可. 新增一种能被识别的属性需要定义读取规则或引用已有读取组. 要让它改变伤害, 还得有脚本或其他逻辑使用它.

以本目录的离线参考和用户提供的配置为依据. 文件路径如 `attribute/` 均相对服务器的 `plugins/Assiya/`. 没有服务器文件时直接按默认配置给出可复制的内容, 标明假设. 有自定义配置时沿用本服的 id, 名称, 读取组和脚本约定. 若差异会改变结果, 只索取相关片段或插件版本, 无需下载源码或打开网站.

## 按任务查阅

只打开与当前问题匹配的入口. 入口列出多个场景时, 只读对应的详细文件. 例如排查暴击数值先看默认结算, 只有需要修改脚本时才查组件或触发器.

| 用户要做什么 | 读取本地文件 |
|---|---|
| 第一次给剑加属性, 或排查装备面板与效果不符 | [从一把剑定位问题](references/quick-start.md) |
| 写装备, 限制穿戴, 自定义文本格式, NBT, 默认属性或公式 | [属性与读取规则](references/configuration.md) |
| 安装, 发临时属性, 查询来源, 显示 PAPI 变量, 排查没有生效 | [命令与运行环境](references/operations.md) |
| 核算默认 PVP/PVE 攻防, 护甲穿透, 雷击, 暴击和真伤 | [战斗结算算例](references/combat.md) |
| 编写攻击, 防御, 击杀, 刷新或定时触发的 handler | [脚本与触发器](references/scripting.md) |
| 区分攻防双方, 修改伤害项, 取消伤害或在结算后取值 | [处理器与组件](references/components.md) |
| 给 MythicMobs 怪物配属性, 编写技能, 条件或占位符 | [MythicMobs 接入](references/mythicmobs.md) |
| 保留 AttributePlus 脚本或附属, 排查兼容问题 | [AP 兼容接入](references/migration.md) |
| 把 AP 属性重写为 Assiya 原生配置和脚本 | [AP 行为迁移](references/ap-rewrite.md) |
| 在插件中读写属性, 注册扩展或管理实体任务 | [开发接口](references/api.md) |

## 交付与核对

交付配置时写明文件位置和合并层级, 保留无关条目. 跨文件示例要让 id 和参数逐一对应. 给出一条能观察到变化的操作及预期结果, 有条件限制时再给一个不应生效的对照. 仅在获得授权后操作服务器, 区分静态核对和实际观察到的结果.
