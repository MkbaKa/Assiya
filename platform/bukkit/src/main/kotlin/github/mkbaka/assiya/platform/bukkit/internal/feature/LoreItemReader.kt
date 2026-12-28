package github.mkbaka.assiya.platform.bukkit.internal.feature

import github.mkbaka.assiya.common.parser.part.AttributeSourcePart
import github.mkbaka.assiya.common.parser.part.TextAttributeSourcePart
import github.mkbaka.assiya.platform.bukkit.api.reader.ItemReader
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.uncolored
import org.bukkit.inventory.ItemStack
import java.lang.invoke.MethodHandles

object LoreItemReader : ItemReader {

    private val paper = try {
        PaperLore()
    } catch (_: ReflectiveOperationException) {
        null
    } catch (_: LinkageError) {
        null
    }

    override fun read(item: ItemStack): AttributeSourcePart? = readText(item)

    internal fun readText(item: ItemStack): TextAttributeSourcePart? {
        val direct = try {
            paper?.read(item)
        } catch (_: LinkageError) {
            null
        }
        val lines = direct ?: item.itemMeta?.lore.orEmpty().uncolored()
        return if (lines.isEmpty()) null else TextAttributeSourcePart(lines)
    }

    // 只绑定公开方法。旧版本、非标准物品或不同实现继续走 ItemMeta。
    private class PaperLore {
        private val craft = Class.forName("org.bukkit.craftbukkit.inventory.CraftItemStack")
        private val type = Class.forName("io.papermc.paper.datacomponent.item.PaperItemLore")
        private val component = Class.forName("net.minecraft.network.chat.Component")
        private val vanilla = Class.forName("net.minecraft.network.chat.MutableComponent")
        private val lookup = MethodHandles.publicLookup()
        private val handle = lookup.unreflect(type.getMethod("getHandle"))
        private val lines = lookup.unreflect(handle.type().returnType().getMethod("lines"))
        private val string = lookup.unreflect(component.getMethod("getString"))
        private val legacy = lookup.unreflect(Class.forName("org.bukkit.craftbukkit.util.CraftChatMessage")
            .getMethod("fromComponent", component))
        private val lore = io.papermc.paper.datacomponent.DataComponentTypes.LORE

        fun read(item: ItemStack): List<String>? {
            if (item.javaClass != craft) return null
            if (!item.isDataOverridden(lore)) return emptyList()
            val data = item.getData(lore) ?: return emptyList()
            if (!type.isInstance(data)) return null
            val raw = lines.invoke(handle.invoke(data)) as List<*>
            // 所属线程内提取纯文本，绝不跨线程传递组件。特殊包装和内嵌色码沿用 Bukkit 转换。
            return raw.map { line ->
                val text = if (vanilla.isInstance(line)) string.invoke(line) as String else null
                if (text != null && '§' !in text) text else (legacy.invoke(line) as String).uncolored()
            }
        }
    }

}
