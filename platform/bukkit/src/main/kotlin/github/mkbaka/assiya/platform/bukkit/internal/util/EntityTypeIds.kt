package github.mkbaka.assiya.platform.bukkit.internal.util

import org.bukkit.Keyed
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import java.lang.reflect.Modifier

internal object EntityTypeIds {

    @Suppress("DEPRECATION")
    fun excluded(entity: Entity, ids: Set<String>): Boolean {
        if (ids.isEmpty()) return false
        val type = entity.type
        val id = if (type == EntityType.UNKNOWN) {
            unknownId(entity)
        } else {
            typeKey(type) ?: legacyId(type.getName(), type.name)
        }
        return id != null && id in ids
    }

    // 1.12.2 的 EntityType 尚未实现 Keyed. 保留运行时的接口检查.
    private fun typeKey(type: Enum<*>): String? = (type as? Keyed)?.key?.toString()

    fun legacyId(bukkitName: String?, enumName: String): String? {
        val name = bukkitName ?: return when (enumName) {
            "TIPPED_ARROW" -> "minecraft:arrow"
            "LINGERING_POTION" -> "minecraft:potion"
            else -> null
        }
        val id = if (':' in name) name else "minecraft:$name"
        return if (id == "minecraft:xp_bottle") "minecraft:experience_bottle" else id
    }

    private fun unknownId(entity: Entity): String? = try {
        UnknownIds.get(entity.javaClass)?.invoke(entity)
    } catch (_: ReflectiveOperationException) {
        null
    } catch (_: SecurityException) {
        null
    } catch (_: LinkageError) {
        null
    }

    // 混合端可能将多种模组实体映射到 UNKNOWN, 仅在遇到它时按包装类查找原生 ID 读取方法.
    private object UnknownIds : ClassValue<((Entity) -> String?)?>() {
        override fun computeValue(type: Class<*>): ((Entity) -> String?)? {
            val craft = generateSequence<Class<*>>(type) { it.superclass }
                .firstOrNull { it.simpleName == "CraftEntity" } ?: return null
            return findNativeId(craft)
        }
    }

    private fun findNativeId(craft: Class<*>): ((Entity) -> String?)? {
        val handle = craft.getMethod("getHandle")
        val entity = handle.returnType
        if (Keyed::class.java.isAssignableFrom(EntityType::class.java)) {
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
