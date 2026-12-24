# 取消, 传值和回调

下列语句用在已有的 Groovy handler 方法内, 按需导入上面的组件包中的类.

```groovy
// 先执行的属性标记本次格挡, 并阻止稍后执行的暴击属性
processor.get(CustomDataComponent.@Key)?.put('frost:blocked', true)
processor.get(CancellableAttributeComponent.@Key)?.setCancelled('crit', true)
```

后续脚本用 `Boolean.TRUE.equals(processor.get(CustomDataComponent.@Key)?.get('frost:blocked'))` 取标记. 这种数据只在本次过程内传递. 不要用全局静态字段串联两次命中.

- 只退出当前方法用 `return`. 取消某个属性用 `CancellableAttributeComponent`, 传属性 ID, 不会撤回已经执行的效果.
- 取消整个过程用 `processor.get(CancellableComponent.@Key)?.setCancelled(true)`. 默认跳过后续普通处理器, 触发设置 `ignore-cancelled: true` 可让该处理器在过程取消后仍执行. 单项取消, 持有检查和其他过滤仍生效.
- `processor.get(CallbackComponent.@Key)?.callback { ... }` 登记收尾动作, 例如发送战斗消息. 默认取消时跳过. `callback(true) { ... }` 即使过程取消也执行, 适用于通知取消原因. 它和触发设置相互独立. 回调由过程主动调用, 不会自动切到实体线程.
- 默认击杀脚本只有在过程取消且 `reviveHealth` 非空时才取消死亡, 复活生命值不超过死者上限. MythicMobs v4 可能在死亡取消后仍清除怪物登记, 使其失去原技能和身份. 不能确认死者归属和兼容性时不要设置复活值.

闪避成功时, 先取消过程再直接调用 `ScriptTools.sendCombatMessage(attribute, processor)`. 此时结果已经确定, 普通回调反而会因取消被跳过. 只有其他脚本确实会读取时才额外写入共享标记. 需要显示结算数值时见[霜击消息](frost.md).
