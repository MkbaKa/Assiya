# 在一次触发中选对组件

写完整脚本见 [Groovy 示例](scripting.md). 判断一段代码应改哪里, 先看结果要保留多久:

| 目标 | 数据放在哪里 |
|---|---|
| 调整某项属性的固定参数 | YAML 的 `options`, 用 `attribute.get(OptionsComponent.@Key)` 读取 |
| 在当前命中里传递标记或改变伤害 | 同一 Processor 上的 `CustomDataComponent` 或 `DamageMultipleComponent` |
| 给实体添加下次刷新后仍存在的属性 | 用独立来源 ID 提交属性源, 见 [API](api.md). 正在执行 `onUpdate` 时用 `processor.context` |

- [查实体和取值](scripts/values.md): 攻防双方, 发射者和抛射物, 事件, 技能与治疗.
- [修改伤害](scripts/damage.md): 选择伤害 ID, 计算总和, 确认事件写回时机.
- [取消, 传值和回调](scripts/callbacks.md): 跳过单个属性, 取消整次伤害, 发送消息或处理复活.
- [快照与过程构造](scripts/processor.md): 确认读取时机, 排查自建过程与 fork 缺少组件.
