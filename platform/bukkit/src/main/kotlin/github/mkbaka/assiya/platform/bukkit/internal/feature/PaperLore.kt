package github.mkbaka.assiya.platform.bukkit.internal.feature

import io.papermc.paper.datacomponent.DataComponentTypes
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import org.bukkit.inventory.ItemStack

@Suppress("UnstableApiUsage")
internal class PaperLore {

    fun read(item: ItemStack): List<String>? {
        if (!item.isDataOverridden(DataComponentTypes.LORE)) return emptyList()
        val lore = item.getData(DataComponentTypes.LORE) ?: return emptyList()
        return plainLines(lore.lines())
    }

    // 保留空行和原始行号. 翻译等特殊组件以及内嵌颜色码交给 ItemMeta 按服务器规则转换.
    internal fun plainLines(lines: List<Component>): List<String>? {
        val result = ArrayList<String>(lines.size)
        for (line in lines) {
            if (line !is TextComponent) return null
            val text = if (line.children().isEmpty()) {
                line.content()
            } else {
                buildString { if (!appendText(line)) return null }
            }
            if ('§' in text) return null
            result.add(text)
        }
        return result
    }

    private fun StringBuilder.appendText(component: Component): Boolean {
        if (component !is TextComponent) return false
        append(component.content())
        for (child in component.children()) {
            if (!appendText(child)) return false
        }
        return true
    }
}
