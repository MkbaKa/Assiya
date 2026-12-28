package github.mkbaka.assiya.platform.bukkit.internal.feature

import github.mkbaka.assiya.common.parser.part.AttributeSourcePart
import github.mkbaka.assiya.common.parser.part.TextAttributeSourcePart
import github.mkbaka.assiya.platform.bukkit.api.reader.ItemReader
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.uncolored
import org.bukkit.inventory.ItemStack

object LoreItemReader : ItemReader {

    // 用 Bukkit API 的类加载器检查组件支持, 旧服无需加载 PaperLore 及其依赖.
    private val direct = ItemStack::class.java
        .getResource("/io/papermc/paper/datacomponent/DataComponentTypes.class")
        ?.let { PaperLore() }

    override fun read(item: ItemStack): AttributeSourcePart? {
        val lines = direct?.read(item) ?: item.itemMeta?.lore.orEmpty().uncolored()
        return if (lines.isEmpty()) null else TextAttributeSourcePart(lines)
    }

}
