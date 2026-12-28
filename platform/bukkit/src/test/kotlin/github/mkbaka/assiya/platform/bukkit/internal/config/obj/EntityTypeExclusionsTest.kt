package github.mkbaka.assiya.platform.bukkit.internal.config.obj

import github.mkbaka.assiya.platform.bukkit.api.config.MapConfigNode
import github.mkbaka.assiya.platform.bukkit.internal.util.EntityTypeIds
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EntityTypeExclusionsTest {

    @Test
    fun missingKeysAndExplicitlyEmptyListsHaveDifferentMeanings() {
        val defaults = config()
        assertEquals(setOf("minecraft:armor_stand"), defaults.DEFAULT_ATTRIBUTES_EXCLUDED_ENTITY_TYPES)
        assertEquals(
            setOf("minecraft:snowball", "minecraft:egg", "minecraft:ender_pearl", "minecraft:experience_bottle"),
            defaults.PROJECTILE_INHERITANCE_EXCLUDED_TYPES
        )
        assertFalse(EntityTypeIds.excluded(entity(EntityType.ARROW), defaults.PROJECTILE_INHERITANCE_EXCLUDED_TYPES))
        assertFalse(EntityTypeIds.excluded(entity(EntityType.TRIDENT), defaults.PROJECTILE_INHERITANCE_EXCLUDED_TYPES))
        val none = config(emptyList(), emptyList())
        assertTrue(none.DEFAULT_ATTRIBUTES_EXCLUDED_ENTITY_TYPES.isEmpty())
        assertTrue(none.PROJECTILE_INHERITANCE_EXCLUDED_TYPES.isEmpty())
    }

    @Test
    fun unqualifiedTypesOnlyExcludeVanillaEntitiesAndProjectiles() {
        val overrides = config(entities = listOf("pig"), projectiles = listOf("arrow"))
        val entities = overrides.DEFAULT_ATTRIBUTES_EXCLUDED_ENTITY_TYPES
        val projectiles = overrides.PROJECTILE_INHERITANCE_EXCLUDED_TYPES
        assertTrue(EntityTypeIds.excluded(entity(EntityType.PIG), entities))
        assertTrue(EntityTypeIds.excluded(entity(EntityType.ARROW), projectiles))
        assertFalse("examplemod:pig" in entities)
        assertFalse("examplemod:arrow" in projectiles)
    }

    @Test
    fun shorthandAndFullVanillaIdsDeduplicateWithoutMergingModdedIds() {
        val overrides = config(
            entities = listOf("pig", "minecraft:pig", "examplemod:pig"),
            projectiles = listOf("arrow", "minecraft:arrow", "examplemod:arrow")
        )
        assertEquals(setOf("minecraft:pig", "examplemod:pig"), overrides.DEFAULT_ATTRIBUTES_EXCLUDED_ENTITY_TYPES)
        assertEquals(setOf("minecraft:arrow", "examplemod:arrow"), overrides.PROJECTILE_INHERITANCE_EXCLUDED_TYPES)
    }

    @Test
    fun exclusionsAreIndependentAndKeepFullNamespaces() {
        val modded = listOf("examplemod:egg", "others:egg", "examplemod:egg")
        val overrides = config(projectiles = modded)
        assertEquals(setOf("examplemod:egg", "others:egg"), overrides.PROJECTILE_INHERITANCE_EXCLUDED_TYPES)
        val armorStand = entity(EntityType.ARMOR_STAND)
        assertTrue(EntityTypeIds.excluded(armorStand, overrides.DEFAULT_ATTRIBUTES_EXCLUDED_ENTITY_TYPES))
        assertFalse(EntityTypeIds.excluded(armorStand, config(entities = emptyList()).DEFAULT_ATTRIBUTES_EXCLUDED_ENTITY_TYPES))
        assertFalse(EntityTypeIds.excluded(entity(EntityType.EGG), overrides.PROJECTILE_INHERITANCE_EXCLUDED_TYPES))
        assertFalse(EntityTypeIds.excluded(entity(EntityType.UNKNOWN), setOf("minecraft:unknown")))
        assertFalse(EntityTypeIds.excluded(entity(null), emptySet()))
    }

    @Test
    fun legacyRegistryKeyWinsAndOnlyTheVanillaBottleIsRenamed() {
        assertEquals("minecraft:experience_bottle", EntityTypeIds.legacyId(null, "xp_bottle"))
        assertEquals("minecraft:experience_bottle", EntityTypeIds.legacyId("minecraft:xp_bottle", null))
        assertEquals("mod:xp_bottle", EntityTypeIds.legacyId("mod:xp_bottle", "xp_bottle"))
        assertEquals("mod:arrow", EntityTypeIds.legacyId(null, "mod:arrow"))
        assertNull(EntityTypeIds.legacyId(null, null))
    }

    private fun config(entities: List<String>? = null, projectiles: List<String>? = null): ConfigGlobal {
        val data = mutableMapOf<String, Any>("formats" to mapOf("roman" to emptyMap<String, Int>()))
        if (entities != null) data["default-attributes"] = mapOf("excluded-entity-types" to entities)
        if (projectiles != null) data["projectile-inheritance"] = mapOf("excluded-types" to projectiles)
        return ConfigGlobal(MapConfigNode(data))
    }

    private fun entity(type: EntityType?): Entity {
        val api = Entity::class.java
        return Proxy.newProxyInstance(api.classLoader, arrayOf(api)) { _, method, _ ->
            if (method.name == "getType" && type != null) type else error("Unexpected entity call: $method")
        } as Entity
    }
}
