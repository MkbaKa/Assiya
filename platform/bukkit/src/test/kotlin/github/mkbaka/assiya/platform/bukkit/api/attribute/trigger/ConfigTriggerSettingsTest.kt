package github.mkbaka.assiya.platform.bukkit.api.attribute.trigger

import github.mkbaka.assiya.platform.bukkit.api.config.MapConfigNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConfigTriggerSettingsTest {

    @Test
    fun missingValuesKeepTheTriggerDefaults() {
        val settings = ConfigTriggerSettings.root(MapConfigNode(emptyMap())).child(null)
        assertFalse(settings.alwaysRun)
        assertFalse(settings.ignoreCancelled)
        assertNull(settings.handler)
    }

    @Test
    fun fixedSettingsResolveChildOverridesAndParentValuesWhenLoaded() {
        val parent = mutableMapOf<String, Any?>(
            "always-run" to true,
            "ignore-cancelled" to true,
            "handler" to "default",
            "option" to 1
        )
        val child = mutableMapOf<String, Any?>("always-run" to false, "handler" to "attack")
        val root = ConfigTriggerSettings.root(MapConfigNode(parent))
        val inherited = root.child(null)
        val attack = root.child(MapConfigNode(child))

        child.clear()
        parent["ignore-cancelled"] = false
        parent["handler"] = "changed"
        parent["option"] = 2

        assertTrue(inherited.alwaysRun)
        assertTrue(inherited.ignoreCancelled)
        assertEquals("default", inherited.handler)
        assertFalse(attack.alwaysRun)
        assertTrue(attack.ignoreCancelled)
        assertEquals("attack", attack.handler)
        assertEquals(2, attack.get<Int>("option"))
    }

}
