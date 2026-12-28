package github.mkbaka.assiya.platform.bukkit.internal.feature

import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.uncolored
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PaperLoreTest {

    @Test
    fun styledTextMatchesUncoloredLegacyLinesIncludingBlanks() {
        val lines = listOf(
            Component.empty(),
            Component.text("无关文本", NamedTextColor.GREEN),
            Component.text("攻击", TextColor.color(0x00FFAA))
                .append(Component.text("力: ").decorate(TextDecoration.BOLD).append(Component.text("10"))),
            Component.empty(),
            Component.text("等级要求: 5", NamedTextColor.RED)
        )
        val legacy = listOf("", "§a无关文本", "§x§0§0§F§F§A§A攻击§l力: 10", "", "§c等级要求: 5")
        assertEquals(legacy.uncolored(), PaperLore().plainLines(lines))
    }

    @Test
    fun embeddedCodesAndTranslationsRequireServerConversion() {
        val lore = PaperLore()
        assertNull(lore.plainLines(listOf(Component.text("攻击力: §a10"))))
        assertNull(lore.plainLines(listOf(Component.text("前缀").append(Component.translatable("item.name")))))
    }
}
