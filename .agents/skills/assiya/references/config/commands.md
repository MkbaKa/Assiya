# 命令与权限

下表省略命令前缀 `/assiya `. 尖括号必填, 方括号可选, 输入时去掉括号. 用实际玩家名替换 Steve.

| 命令 | 权限 | 用途 |
| --- | --- | --- |
| `status <玩家>` | `assiya.command.status` | 所有来源合并后的属性 |
| `source list <玩家>` | `assiya.command.source.list` | 查实际来源名 |
| `source info <玩家> <来源>` | `assiya.command.source.info` | 查单个来源, 名称可用 Tab 补全 |
| `source give <玩家> <来源> <优先级> <属性文本> [秒数] [silent]` | `assiya.command.source.give` | 添加来源, 同名覆盖 |
| `source remove <玩家> <来源> [silent]` | `assiya.command.source.remove` | 移除指定来源 |
| `reload [模块]` | `assiya.command.reload` | 默认 `all`, 可选 `script`, `reader`, `formula`, `condition`, `attribute`, `mythicmobs` |

给玩家一个 60 秒的临时加成, 查看后提前移除. 先查来源, 选择未占用的名称. 多条属性用半角逗号紧连, 整个属性文本不能含空格. 来源优先级用整数. 秒数默认 `-1` (持续到下线, 不作永久保存承诺). `silent` 默认 `false`, 设为 `true` 时不向执行者发给予或移除提示.

```text
/assiya source list Steve
/assiya source give Steve demo-buff 100 物理伤害100,暴击几率50 60 false
/assiya source info Steve demo-buff
/assiya status Steve
/assiya source remove Steve demo-buff false
```

## 定位没有生效的环节

1. 改单个模块用对应 `reload`, 改全局配置或跨模块用 `/assiya reload`. 检查加载报错, 切换手持或重新穿戴, 等待读取. 新增的脚本和其引用必须同时可用.
2. `source list` 找不到预期来源, 先看是否装备到正确槽位, 临时来源是否到期或被同名覆盖. `source info` 缺某条数值, 按[配置参考](../configuration.md)查读取名, 规则先后, 条件范围和 NBT 路径.
3. 单源正确但合计不符, 用 `status` 检查其他来源, 捕获组合并方式和百分比基数. 只有 [PAPI](placeholders.md) 异常时核对槽位拼写, 来源转义和字段是否存在.
4. 面板正确但游戏行为不符, 查 `handler`, `triggers`, 优先级, 脚本取的字段和公式返回值. 常驻效果还要卸装检查旧加成是否消失.
