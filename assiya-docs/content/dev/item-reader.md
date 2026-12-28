# 对单个物品的解析

向 [ItemReaderRegistry](https://github.com/MkbaKa/Assiya/blob/main/platform/bukkit/src/main/kotlin/github/mkbaka/assiya/platform/bukkit/internal/registry/ItemReaderRegistry.kt) 中注册你的读取实现即可。

## 实现

Assiya 提供了两种物品读取方式，一种是普通的 Lore 文本读取，另一种为基于 NeigeItems 实现的 [NBT 读取](../config/nbt.md)。

装备刷新时，Assiya 在实体所属线程调用 `ItemReader.read(item)` 提取物品数据，再到后台解析返回的 `AttributeSourcePart`。请在 `read` 内取出需要的文本或其他数据，不要把原物品或其可变数据的引用留到后台使用。注册多个读取器时，每个读取器返回的片段都会参与解析。

下面的示例从物品中读取 Lore，去色后返回独立的文本片段。

```kotlin
import github.mkbaka.assiya.common.parser.part.AttributeSourcePart
import github.mkbaka.assiya.common.parser.part.TextAttributeSourcePart
import github.mkbaka.assiya.platform.bukkit.api.reader.ItemReader
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.uncolored
import org.bukkit.inventory.ItemStack

object LoreItemReader : ItemReader {

    override fun read(item: ItemStack): AttributeSourcePart? {
        val lore = item.itemMeta?.lore.orEmpty()

        return when {
            lore.isEmpty() -> null

            else -> TextAttributeSourcePart(lore.uncolored())
        }
    }

}

```
