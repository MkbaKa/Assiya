package github.mkbaka.assiya.platform.bukkit.api.reader

import github.mkbaka.assiya.common.parser.part.AttributeSourcePart
import org.bukkit.inventory.ItemStack

fun interface ItemReader {

    /**
     * 在实体所属线程提取物品数据. 装备解析在后台执行, 返回的片段必须独立于物品及其可变状态.
     */
    fun read(item: ItemStack): AttributeSourcePart?

}
