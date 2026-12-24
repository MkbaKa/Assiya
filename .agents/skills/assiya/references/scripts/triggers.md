# 选入口和执行顺序

| triggers | Groovy 方法 | 谁持有属性, 从哪里取值 |
|---|---|---|
| `attack` | `onAttack` | 进攻方, `TriggerComponent`. 远程普通攻击时是抛射物 |
| `defense` | `onDefense` | 受击方, `TargetComponent` |
| `kill` | `onKill` | 击杀者, `TriggerComponent`. 死亡事件见 `TriggerByKillComponent` |
| `timer` | `onTimer` | 在线玩家, `TriggerComponent`. 指定正整数 `period`, 单位 tick |
| `update` | `onUpdate` | 本次刷新中的实体, 用 `UpdateProcessor.getValue` 读正在计算的值 |
| `heal` | `onHeal` | 默认扩展示例, 依赖 `scripts/handler/trigger/heal.groovy` 注册. 读 `TriggerComponent`, 向 `HealMultipleComponent` 追加治疗 |

- 新脚本优先 Groovy. JavaScript 使用 Nashorn, 主要用于旧脚本迁移. `handler` 从 `scripts/` 下开始写, 省略后缀, 不要让两种脚本占用同一路径 ID. 包名与目录对应, 如 `scripts.attribute.fight`. 无状态时用 `@CompileStatic` 标注顶级静态方法, 如 `static void onAttack(Attribute attribute, BukkitProcessor processor)`. 用 import 引入类型. 需要组织字段和方法时见[力量示例](update.md). 可选的 `static void onEnable()` 在脚本加载时执行, `static void onDisable()` 在卸载时执行, 重载时注意释放旧注册.
- 单个入口写 `triggers: attack`. `triggers: [attack, kill]` 要求同一脚本同时有两个方法. 分开写时用映射, 子项未指定的设置继承属性层. `options` 只提供数据, 需要脚本主动读取.
- 同一执行序列按 `priority` 升序, 默认 0, 同值按属性 ID 排. 进攻和防御共用序列, 击杀等另排. 默认只运行持有该属性的一侧. `always-run: true` 只跳过持有检查, 常用于卸装清理.

若 B 必须读到 A 写入的值, 给 B 更大的 `priority`, 避免改名就改变顺序. 只供 A 读取的辅助属性不需要 handler.
