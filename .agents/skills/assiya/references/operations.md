# 安装, 命令, PAPI 与排查

- [查询来源, 发放或移除临时加成, 命令权限, 重载与排查](config/commands.md)
- [显示玩家合计, 装备, 来源或战斗状态的 PAPI 变量](config/placeholders.md)
- [调整 config.yml, 换装延迟, 战斗状态和回血](config/settings.md)

## 安装与第一次确认

公开测试环境: Paper 1.12.2 / 1.21.11, Folia 1.21.11. Spigot 不受支持. 必装 PlaceholderAPI. 用内置 NBT 读取时装 NeigeItems, 对接怪物属性和技能时装 MythicMobs v4 或 v5. 停服安装插件后启动, 确认插件启用并生成 `plugins/Assiya/`. 全局配置在 `config.yml`, 语言在 `lang/`, 脚本在 `scripts/`. 物品与规则见[配置参考](configuration.md).

以[快速上手中的剑](quick-start.md)为例, 装备刷新后执行 `/assiya source info Steve assiya:equipment:main_hand` 看主手, 再用 `/assiya status Steve` 悬停查看各属性. 没写范围时 `min` 和 `max` 都是 0. 额外的生命上限 100 来自 `default-attributes.player`.
