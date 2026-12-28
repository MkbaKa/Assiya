package github.mkbaka.assiya.platform.bukkit.internal.feature

import github.mkbaka.assiya.common.parser.part.AttributeSourcePart
import github.mkbaka.assiya.common.parser.part.TextAttributeSourcePart
import github.mkbaka.assiya.platform.bukkit.api.reader.ItemReader
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.uncolored
import org.bukkit.inventory.ItemStack

object LoreItemReader : ItemReader {

    private val direct = try {
        Class.forName("io.papermc.paper.datacomponent.DataComponentTypes", false, javaClass.classLoader).getField("LORE")
        PaperLore()
    } catch (_: ReflectiveOperationException) {
        null
    }

    override fun read(item: ItemStack): AttributeSourcePart? {
        val lines = direct?.read(item) ?: item.itemMeta?.lore.orEmpty().uncolored()
        return if (lines.isEmpty()) null else TextAttributeSourcePart(lines)
    }

}
