# 扩展物品输入

内置 Lore 和 NeigeItems NBT 读取已覆盖常见输入. 新增格式实现 ItemReader, 无匹配返回 null. 例如仅将以 `试炼:` 开头的物品显示名转成`试炼打击: 数值` (需已配置该读取名, 或使用[注册示例](registration.md)), 不重复读取 Lore:

```kotlin
import github.mkbaka.assiya.common.parser.part.AttributeSourcePart
import github.mkbaka.assiya.common.parser.part.TextAttributeSourcePart
import github.mkbaka.assiya.platform.bukkit.api.reader.ItemReader
import github.mkbaka.assiya.platform.bukkit.internal.registry.ItemReaderRegistry
import org.bukkit.inventory.ItemStack

object TrialNameReader : ItemReader {
    override fun read(item: ItemStack): AttributeSourcePart? {
        val meta = item.itemMeta ?: return null
        if (!meta.hasDisplayName()) return null
        val name = meta.displayName
        if (!name.startsWith("试炼:")) return null
        val amount = name.removePrefix("试炼:").trim().toDoubleOrNull() ?: return null
        return TextAttributeSourcePart(listOf("试炼打击: $amount"))
    }
}

fun registerTrialItems() {
    ItemReaderRegistry.register("example:trial-name", TrialNameReader)
}
```
