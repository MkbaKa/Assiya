package github.mkbaka.assiya.platform.bukkit.internal.util

import org.bukkit.Keyed
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import java.lang.reflect.Modifier

internal object EntityTypeIds {

    private val keyed = Keyed::class.java.isAssignableFrom(EntityType::class.java)

    @Suppress("DEPRECATION")
    fun excluded(entity: Entity, ids: Set<String>): Boolean {
        if (ids.isEmpty()) return false
        val type = entity.type
        val id = if (keyed && type != EntityType.UNKNOWN) {
            type.key.toString()
        } else {
            // 旧版 Bukkit 名称缺少命名空间. 混合端也可能将多个实体映射到 UNKNOWN.
            val registered = nativeId.get(entity.javaClass)?.invoke(entity)
            if (keyed) registered else legacyId(registered, type.takeUnless { it == EntityType.UNKNOWN }?.getName())
        }
        return id != null && id in ids
    }

    internal fun legacyId(registered: String?, bukkitName: String?): String? {
        val id = registered ?: bukkitName?.let { if (':' in it) it else "minecraft:$it" } ?: return null
        return if (id == "minecraft:xp_bottle") "minecraft:experience_bottle" else id
    }

    private val nativeId = object : ClassValue<((Entity) -> String?)?>() {
        override fun computeValue(type: Class<*>): ((Entity) -> String?)? {
            val craft = generateSequence<Class<*>>(type) { it.superclass }
                .firstOrNull { it.simpleName == "CraftEntity" } ?: return null
            return findNativeId(craft)
        }
    }

    private fun findNativeId(craft: Class<*>): ((Entity) -> String?)? {
        val handle = craft.getMethod("getHandle")
        val entity = handle.returnType
        if (keyed) {
            val encode = entity.methods.firstOrNull { it.name == "getEncodeId" && it.parameterCount == 0 }
                ?: return null
            return { encode.invoke(handle.invoke(it)) as? String }
        }

        // Paper 1.12.2 的 EntityTypes 和 Forge 的 EntityList 均按原生实体查询注册键.
        val registryName = if (entity.name == "net.minecraft.entity.Entity") "EntityList" else "EntityTypes"
        val registry = try {
            Class.forName("${entity.`package`.name}.$registryName", false, entity.classLoader)
        } catch (_: ClassNotFoundException) {
            return null
        }
        val key = registry.methods.firstOrNull {
            Modifier.isStatic(it.modifiers) && it.parameterTypes.singleOrNull() == entity &&
                (it.returnType.simpleName == "MinecraftKey" || it.returnType.simpleName == "ResourceLocation")
        } ?: return null
        return { key.invoke(null, handle.invoke(it))?.toString() }
    }
}
