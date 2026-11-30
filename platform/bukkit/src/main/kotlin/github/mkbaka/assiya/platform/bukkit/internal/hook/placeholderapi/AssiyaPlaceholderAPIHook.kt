package github.mkbaka.assiya.platform.bukkit.internal.hook.placeholderapi

import github.mkbaka.assiya.common.base.Status
import github.mkbaka.assiya.platform.bukkit.AssiyaBukkitPlugin
import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import github.mkbaka.assiya.platform.bukkit.api.attribute.component.ReaderComponent
import github.mkbaka.assiya.platform.bukkit.internal.equipment.slot.BukkitEquipmentSlot
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.format
import github.mkbaka.bukkitksp.annotation.Awake
import github.mkbaka.bukkitksp.annotation.LifeCycle
import me.clip.placeholderapi.PlaceholderAPI
import org.bukkit.Bukkit
import org.bukkit.OfflinePlayer
import org.bukkit.entity.Player
import pers.neige.colonel.argument
import pers.neige.colonel.arguments.impl.StringArgument
import pers.neige.colonel.context.Context
import pers.neige.colonel.literal
import pers.neige.colonel.node.Node
import pers.neige.colonel.reader.StringReader
import pers.neige.colonel.root

object AssiyaPlaceholderAPIHook {

    private var hooked = false

    private val expansion by lazy {
        val node = root<OfflinePlayer, String>("assiya") {
            // %assiya_attr_<name>_<capture>_[<default>]%
            literal("attr") {
                attributeArguments()
            }

            // %assiya_equipment_<slot>_<name>_<capture>_[<default>]%
            literal("equipment") {
                argument("slot", StringArgument()) {
                    attributeArguments("slot") { context, _ ->
                        val slotName = context.getArgument<String>("slot")
                        BukkitEquipmentSlot.entries.firstOrNull {
                            it.source.equals(slotName.replace('-', '_'), ignoreCase = true)
                        }?.sourceId
                    }
                }
            }

            // %assiya_source_<source>_<name>_<capture>_[<default>]%
            literal("source") {
                argument("source", StringArgument()) {
                    attributeArguments("source") { context, _ -> context.getArgument("source") }
                }
            }

            literal("in-combat") {
                setExecutor { context ->
                    val player = context.source ?: return@setExecutor "false"
                    AssiyaAPI.getSession(player.uniqueId)
                        ?.combatState?.inCombat?.toString()
                        ?: "false"
                }
            }
        }

        val desc = AssiyaBukkitPlugin.INSTANCE.description
        PlaceholderExpansionWrapper(
            "assiya",
            desc.authors.joinToString(", "),
            desc.version
        ) { player, params ->
            if (player == null) ""
            else node.execute(StringReader.of(params, '_', '\\'), player) { "Invalid action: $params" } ?: ""
        }
    }

    private fun Node<OfflinePlayer, String>.attributeArguments(
        sourceArgument: String? = null,
        resolveSource: (Context<OfflinePlayer, String>, String) -> String? = { _, attributeId -> attributeId }
    ) {
        argument("attr", StringArgument()) {
            argument("capture", StringArgument()) {
                argument("default", StringArgument<OfflinePlayer, String>().setDefaultValue(null)) {
                    setExecutor { context ->
                        val default = context.getArgument<String?>("default")
                        val player = context.source ?: return@setExecutor ""
                        val attribute = context.getArgument<String>("attr")
                        val capture = context.getArgument<String>("capture")

                        // 若属性不存在或者没有 reader 返回默认值
                        val attr = AssiyaAPI.getAttribute(attribute) ?: return@setExecutor default ?: ""
                        val reader = attr[ReaderComponent]?.reader ?: return@setExecutor default ?: ""

                        val snapshot = AssiyaAPI.getSession(player.uniqueId)?.attribute?.snapshot
                        val status = if (sourceArgument == null) {
                            snapshot?.get(attr.id)
                        } else {
                            val sourceId = resolveSource(context, attr.id)
                            snapshot?.sources?.get(sourceId)?.attributes?.get(attr.id)?.status
                        }
                        if (status == null && default != null) return@setExecutor default

                        // 未指定 default 时保留空状态求值和 reader 的类型默认值
                        val result = reader.read(status ?: Status.empty<Any>(), capture)
                            ?: default
                            ?: reader.defaultValue(capture)

                        return@setExecutor when (result) {
                            is Number -> result.format(2)
                            else -> result?.toString() ?: ""
                        }
                    }
                }
            }
        }
    }

    fun String.parsePAPI(player: Player): String {
        return if (hooked) PlaceholderAPI.setPlaceholders(player, this) else this
    }

    @Awake(lifeCycle = LifeCycle.ENABLE)
    fun enable() {
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            hooked = true
            expansion.register()
        }
    }

    @Awake(lifeCycle = LifeCycle.DISABLE)
    fun disable() {
        if (hooked) {
            expansion.unregister()
        }
    }

}
