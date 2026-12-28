package github.mkbaka.assiya.platform.bukkit

import github.mkbaka.assiya.platform.bukkit.internal.AwakeLifecycle
import github.mkbaka.assiya.platform.bukkit.internal.message.MessageType
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.colored
import org.bukkit.Bukkit
import org.bukkit.plugin.java.JavaPlugin

class AssiyaBukkitPlugin : JavaPlugin() {

    override fun onLoad() {
        AwakeLifecycle.load()
    }

    override fun onEnable() {
        MessageType.PLUGIN_ENABLE.sendTo(
            Bukkit.getConsoleSender(),
            mapOf("server-version" to Bukkit.getBukkitVersion())
        )
        AwakeLifecycle.enable()
        // 在世界和注册表就绪后加载工厂表，不创建方块、触发事件或调用更新。
        val server = Bukkit.getServer()
        if (server.name == "Paper" && server.bukkitVersion.startsWith("26.3-") && Bukkit.isPrimaryThread()) {
            val start = System.nanoTime()
            try {
                Class.forName("org.bukkit.craftbukkit.block.CraftBlockStates", true, server.javaClass.classLoader)
                logger.info("CraftBlockStates ready in ${System.nanoTime() - start} ns")
            } catch (_: ClassNotFoundException) {
                // 不同映射的服务端保留首次调用时的初始化行为。
            }
        }
    }

    override fun onDisable() {
        AwakeLifecycle.disable()
    }

    init {
        INSTANCE = this
    }

    companion object {

        lateinit var INSTANCE: AssiyaBukkitPlugin

        val PLUGIN_NAME: String by lazy {
            "&9&lAssi&b&lya".colored()
        }

        val PREFIX: String by lazy { "&8[$PLUGIN_NAME&8]".colored() }

    }

}
