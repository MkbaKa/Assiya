# 快照推算与实际伤害

以[注册示例](registration.md)中的 `example-strike` 为例, 将其原始捕获组 `value` 加 50 再跑一次属性处理. `total` 是该 reader 的计算结果. 构建器写入时要用真实捕获组名.

```kotlin
import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import github.mkbaka.assiya.platform.bukkit.api.attribute.AttributeSnapshotBuilder
import github.mkbaka.assiya.platform.bukkit.api.handler.component.DamageMultipleComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.processor.DamageProcessor
import org.bukkit.entity.LivingEntity

fun estimate(attacker: LivingEntity, defender: LivingEntity): Double {
    val trial = AttributeSnapshotBuilder(AssiyaAPI.getSnapshot(attacker))
        .addAttribute("example-strike", "value", 50.0)
        .build()
    val processor = DamageProcessor.ofSnapshot(attacker, defender, attackerSnapshot = trial)
    processor.process()
    return processor[DamageMultipleComponent.Key]?.totalDamage ?: 0.0
}
```

`AttributeSnapshotBuilder()` 从空快照开始. `addAttribute` 也接收完整 Status, `setAttribute` 先清掉所有来源对该属性的贡献, `replaceSource` 整体替换一个来源, `removeSource` 删一个来源. 默认来源 `snapshot:temporary`, 默认沿用旧优先级或新来源取 0. 未注册的属性会被忽略. `build()` 不改原快照. `process()` 会运行真实 handler 和回调, 可能产生副作用. 只比属性时停在 build, 处理器累计值也不能当作最终扣血量.

实际结算选一个入口, 避免手动 process 后又重复跑属性:

- 触发属性: `DamageMeta(DamageProcessor.of(attacker, defender, null)).doDamage()`. `DamageMeta` 在 `github.mkbaka.assiya.platform.bukkit.api.damage` 下, 默认 `process = true`.
- 固定伤害: `AssiyaAPI.attackTo(attacker, defender, amount)` 等价于 `DamageMeta.fixedDamage(attacker, defender, amount).doDamage()`. 写入 vanilla 伤害条目, 跳过属性逻辑. 如需定制, 在 doDamage 前设 `ignoreImmunity = true` 清掉结算前的无敌时间, `preventKnockback = true` 阻止击退, 或设 `noDamageTicks` 指定结算后无敌时间.
- 延迟选目标: `DamageMeta.lazyTarget(attacker)` 创建后, 先通过 `TargetLazyComponent.set(...)` 绑定目标再 doDamage. 治疗用 `AssiyaAPI.heal(entity, value)`, 可传 builder 追加组件.

正常顺序为 DamageMetaEvent.Start → 可选的 PreProcess, 属性处理, PostProcess → PreDamage → 检查 CancellableComponent 和 preDamage → 结算 → PostDamage 和 postDamage 回调 → End. Start, PreProcess, PreDamage 可取消, `preDamage` 返回 **true 表示取消**. 在伤害监听中用 `AssiyaAPI.isDamaging(attacker)` 判断是否正执行 Assiya 伤害, 防止递归. 当前上下文可从 `session.damageMetaStack.current` 和 `session.damageProcessorStack.current` 读取.

## 处理器扩展与线程

`BukkitProcessor.defaults()` 提供回调, 单属性取消, 整体取消和自定义数据组件. `formula(id, variables)` 或 `formula(id, builder)` 求值. `WrappedProcessor(processor)` 提供 attackerOrKiller, entity (目标优先), isProjectile, isSkillDamage, getDamage, setDamage, updateDamage 和取消状态. 具体 Key 与读写见[组件](../components.md).

DamageProcessor 还支持 ofProjectile, ofLazyTarget 和 `fork(builder)`, 仅复制 ForkableComponent. 其余工厂为 `HealProcessor.of(entity, value, builder)`, `KillProcessor.of(killer, victim, event)`, `TimerProcessor.of(entity, snapshot, subscribers)` 和 `UpdateProcessor.of(session, context)`.

UpdateProcessor 可直接 `getValue(...)` 读取本轮属性, 通过 context 修改本轮来源. 无 owner 时仍可操作本轮数据, 但没有 TriggerComponent. UpdateProcessor 和 TimerProcessor 可用 `launch(entity, action)` 切回实体上下文. 先取得本轮数值, 不要在延迟执行的动作里再改本轮 context. AttributeUpdateEvent 和 AttributeSourceRemoveEvent 的 Pre/Post 均在后台引擎执行, `event.session.owner` 非空也不代表可以直接读写实体.
