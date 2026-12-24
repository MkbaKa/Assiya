# 操作原版属性

在实体所属线程读写. `VanillaAttributes.of(entity)` 的 maxHealth, movementSpeed, attackDamage, attackSpeed, armor, armorToughness, knockbackResistance, followRange, luck, scale, gravity, jumpStrength 和 `vanilla[attribute]` 要求属性存在. 跨版本优先 `find("max_health")`, 忽略大小写且兼容 GENERIC_, PLAYER_, ZOMBIE_, HORSE_ 前缀, 不支持时返回 null. base 可写, value 是计入修饰器与上下限后的实际值.

```kotlin
import github.mkbaka.assiya.platform.bukkit.api.vanilla.VanillaAttributes
import org.bukkit.attribute.AttributeModifier
import org.bukkit.entity.LivingEntity

fun updateBonus(entity: LivingEntity, bonus: Double) {
    val health = VanillaAttributes.of(entity).find("max_health") ?: return
    val source = "example:health"
    if (bonus > 0.0) {
        health.setTransient(source, bonus, AttributeModifier.Operation.ADD_NUMBER)
    } else {
        health.removeModifier(source)
    }
    if (entity.health > health.value) entity.health = health.value
}
```

用 `namespace:key`, 两段允许小写字母, 数字, 下划线, 连字符和点, key 还允许斜线. `getModifier(source)` 不存在返回 null. setTransient / setPermanent 替换同源, addTransient / addPermanent 同源存在抛错. 临时修饰器不随实体保存, 旧版由插件在退出, 移出世界或停用时清理. 持久修饰器可随实体保存. 先算 ADD_NUMBER 加值, 再算 ADD_SCALAR 比例之和, 最后逐个乘 MULTIPLY_SCALAR_1 的 1 + amount. 如 `(20 + 10) * (1 + 0.5) * (1 + 0.2) = 54`.
