# 全局设置与战斗状态

以下是随附配置的常用值, 先看目标服实际的 `plugins/Assiya/config.yml`. 修改时合并原节点, 保留其他设置.

| 键 | 默认值与作用 |
| --- | --- |
| `default-attributes` | `priority: 80`, `player: ['生命上限 100']`. 不需要则注释掉对应列表. `entity` 给非玩家, 也会与 MM 怪自身配置叠加 |
| `settings.combat-duration` | 10 秒. 默认 `scripts/feature/CombatStateListener.groovy` 在玩家攻击或受击时标记战斗状态 |
| `settings.vanilla-damage` | `true`, 把原版攻击伤害加入计算 |
| `settings.block-damage-indicator` | `true`, 拦截伤害指示粒子需要 PacketEvents 或 ProtocolLib |
| `settings.health-scale` / `settings.health-scale-value` | `true` / 40, 启用血量压缩并设置显示值 |
| `settings.player-session-lifecycle` / `settings.player-session-timeout` | `true` / 600 秒. 默认管理玩家会话, 离线后延迟释放缓存以便重连, 0 为立即清理. 关闭自动管理须由附属接管加载 |
| `settings.timer-reset-period` | 1200 tick, 必须是所有 timer 周期的公倍数 |
| `equipment.initial-refresh-delay-ticks` / `equipment.refresh-delay-ticks` | 默认会话管理下入服首次读取延迟 60 tick, 换装延迟 8 tick, 连续换装只读最后一次 |
| `equipment.source-priority` | `MAIN_HAND`, `OFF_HAND`, `HEAD`, `CHEST`, `LEGS`, `FEET` 依次为 100, 110, 120, 130, 140, 150. 重新读取装备后生效 |
| `mythicmobs.source-priority` | 100, 重载后需重新生成怪物 |
| `parser.cache.maximum-size` / `parser.cache.expire-after-access-seconds` | 文本解析缓存 10000 条, 访问后 600 秒过期 |
| `async.threads` | 0 表示逻辑处理器数量的一半, 修改后重启生效 |

下文路径相对 `plugins/Assiya/`. 战斗状态只是标记. 若想战斗时也回血, 在 `attribute/misc.yml` 已有的 `health-regain.options` 下把 `regain-in-combat` 从 `false` 改成 `true`. 保留 `triggers: timer` 和 `period: 20` (正常 20 TPS 下每秒一次). 让有正数生命恢复的玩家在缺血时分别观察战斗中和脱战后的恢复, 同时查看 `%assiya_in-combat%`. 调整全服脱战时间会影响其他读取这个标记的脚本和技能.
