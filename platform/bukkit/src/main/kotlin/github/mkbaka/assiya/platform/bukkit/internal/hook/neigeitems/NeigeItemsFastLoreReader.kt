package github.mkbaka.assiya.platform.bukkit.internal.hook.neigeitems

import github.mkbaka.assiya.common.parser.part.AttributeSourcePart
import github.mkbaka.assiya.common.parser.part.TextAttributeSourcePart
import github.mkbaka.assiya.platform.bukkit.api.reader.ItemReader
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.uncolored
import org.bukkit.inventory.ItemStack
import pers.neige.neigeitems.libs.bot.inker.bukkit.nbt.NbtUtils

object NeigeItemsFastLoreReader : ItemReader {

    override fun read(item: ItemStack): AttributeSourcePart? {
        val lore = NbtUtils.getLore(item).orEmpty()

        return when {
            lore.isEmpty() -> null

            else -> TextAttributeSourcePart(lore.uncolored())
        }
    }

}
