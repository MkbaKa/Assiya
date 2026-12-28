package github.mkbaka.assiya.platform.bukkit.api.event

import github.mkbaka.assiya.platform.bukkit.api.session.AssiyaSession
import org.bukkit.Bukkit
import org.bukkit.entity.Entity
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * 会话已登记, 可按实体或 UUID 查回, 此时属性可能尚未初始化.
 * 其他线程查到会话时, 本事件也可能尚未派发完毕.
 */
class AssiyaSessionInitEvent(
    val session: AssiyaSession,
    val owner: Entity
) : Event(!Bukkit.isPrimaryThread()) {

    override fun getHandlers(): HandlerList {
        return HANDLERS
    }

    companion object {

        val HANDLERS = HandlerList()

        @JvmStatic
        fun getHandlerList() = HANDLERS

    }

}
