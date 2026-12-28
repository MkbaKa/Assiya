package github.mkbaka.assiya.platform.bukkit.internal.feature

import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import github.mkbaka.assiya.platform.bukkit.api.session.AssiyaSession
import github.mkbaka.assiya.platform.bukkit.internal.config.Config
import github.mkbaka.assiya.platform.bukkit.internal.util.EntityTypeIds
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Projectile

object ProjectileInheritance {

    private const val LAUNCH = "assiya:launch"

    // 同一快照可用于多次登记. 以登记对象的身份判断完成通知属于哪次发射.
    private class Launch(val snapshot: AttributeEngineSnapshot)

    @JvmStatic
    fun launch(projectile: Projectile, shooter: LivingEntity) {
        if (EntityTypeIds.excluded(projectile, Config.global.PROJECTILE_INHERITANCE_EXCLUDED_TYPES)) return
        val session = AssiyaAPI.getSessionOrCreate(projectile)
        inherit(session, shooterSnapshot(shooter))
    }

    // 射手可能已跨区. 只按 UUID 取会话并核对身份, 不在命中区域查询射手的实时状态.
    internal fun shooterSnapshot(shooter: Entity): AttributeEngineSnapshot {
        val session = AssiyaAPI.getSession(shooter.uniqueId)
        if (session == null || session.owner !== shooter || !session.hasAttribute) return AttributeEngineSnapshot.EMPTY
        return session.attribute.snapshot
    }

    internal fun inherit(session: AssiyaSession, snapshot: AttributeEngineSnapshot) {
        val launch = Launch(snapshot)
        session.metadata[LAUNCH] = launch
        AssiyaAPI.addAttributeSnapshot(session, snapshot).whenComplete { _, _ ->
            session.metadata.remove(LAUNCH, launch)
        }
    }

    internal fun projectileSnapshot(projectile: Projectile): AttributeEngineSnapshot {
        val published = AssiyaAPI.getSnapshot(projectile)
        if (!published.isEmpty()) return published

        // 穿透时每次命中都能读取暂存. 若提交和清理恰好发生在两次读取之间, 再取一次正式结果.
        val launch = AssiyaAPI.getSession(projectile)?.getMetadata<Launch>(LAUNCH)
        return launch?.snapshot ?: AssiyaAPI.getSnapshot(projectile)
    }
}
