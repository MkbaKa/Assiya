package github.mkbaka.assiya.platform.bukkit.internal.registry

import github.mkbaka.assiya.platform.bukkit.api.session.AssiyaSession
import org.bukkit.entity.Entity
import java.util.UUID
import java.util.concurrent.ConcurrentMap

// 共享 API 查询使用的登记表, 在没有 Bukkit 服务的测试中观察登记后的通知.
internal fun registerSession(owner: Entity, onCreate: (AssiyaSession) -> Unit = {}): AssiyaSession {
    val sessions = AssiyaSessionRegistry.sessions as ConcurrentMap<UUID, AssiyaSession>
    return sessions.getOrCreateSession(owner, onCreate)
}
