# 读快照和创建过程的边界

属性引擎按队列处理更新和移除. 常规来源操作先累积, 消费到 `Refresh` 时按顺序处理待办, 合并受影响的值并发布新的只读 `AttributeEngineSnapshot`. 在此之前读到的仍可能是上一版. 已传给处理器的快照不会因为随后提交属性而原地改变. 想影响这次攻击, 改此次伤害组件. 想改变本轮属性合并, 改更新上下文.

普通属性脚本直接使用传入的 processor. 如需判断外部插件构造的伤害为何缺少某项数据, 核对其构造入口:

- `DamageProcessor.of` 和 `ofSnapshot` 装配默认能力, 触发者, 固定目标和多项伤害. `ofProjectile` 另加抛射物信息, `ofLazyTarget` 使用延迟目标. 事件和技能来源由调用方另加.
- `ProcessorComponentBuilder` 在构造时组合组件, 构造后的组件表固定, 组件内部的数值仍可改变. `process()` 发布预选订阅列表或整个 damage 序列, 再调用回调. 已预选时不在名单内的属性不会运行.
- `fork()` 只复制实现 `ForkableComponent` 的组件, 保留订阅选择, 可用 builder 补充缺失组件. 例如 `TriggerComponent` 不会自动复制. 不要把分支当成所有对象都独立的完整克隆.
