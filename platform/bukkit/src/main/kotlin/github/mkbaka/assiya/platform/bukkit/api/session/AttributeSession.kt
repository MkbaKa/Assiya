package github.mkbaka.assiya.platform.bukkit.api.session

import github.mkbaka.assiya.common.engine.AttributeEngine
import github.mkbaka.assiya.common.engine.AttributeEngineAction
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.source.AttributeSourceLifecycle
import github.mkbaka.assiya.common.source.AttributeSourcePatch
import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import github.mkbaka.assiya.platform.bukkit.api.condition.ConditionContextImpl
import github.mkbaka.assiya.platform.bukkit.internal.config.Config
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine
import github.mkbaka.assiya.platform.bukkit.internal.registry.AssiyaSessionRegistry
import github.mkbaka.assiya.platform.bukkit.internal.util.EntityTypeIds
import github.mkbaka.assiya.platform.bukkit.internal.util.logEx
import kotlinx.coroutines.CoroutineExceptionHandler
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player

class AttributeSession(
    val assiyaSession: AssiyaSession,
    private val engine: AttributeEngine
) : AutoCloseable {

    @Volatile
    var isClosed: Boolean = false
        private set

    val snapshot: AttributeEngineSnapshot
        get() = engine.snapshot()

    internal fun uses(engine: AttributeEngine): Boolean = this.engine === engine

    internal fun isActiveFor(entity: Entity): Boolean = !isClosed && assiyaSession.owner === entity

    fun refreshDefaultAttributes() {
        refreshDefaultAttributes(assiyaSession.owner ?: return)
    }

    internal fun refreshDefaultAttributes(owner: Entity) {
        // 投射物可能继承了同名来源, 初始化和重载都不能改动它.
        if (owner !is LivingEntity) return
        BukkitCoroutine.launch(owner, context = CoroutineExceptionHandler { _, cause ->
            logEx(cause, "Failed to refresh default attributes")
        }) {
            if (isActiveFor(owner) && AssiyaSessionRegistry[assiyaSession.ownerUUID] === assiyaSession) {
                refreshDefaultAttributes0(owner)
            }
        }
    }

    private fun refreshDefaultAttributes0(owner: LivingEntity) {
        val config = Config.global
        val parsed = if (owner is Player) {
            config.DEFAULT_ATTRIBUTES_PLAYER
        } else {
            config.DEFAULT_ATTRIBUTES_ENTITY?.takeUnless {
                EntityTypeIds.excluded(owner, config.DEFAULT_ATTRIBUTES_EXCLUDED_ENTITY_TYPES)
            }
        }
        if (parsed == null) {
            AssiyaAPI.takeAttribute(assiyaSession, DEFAULT_SOURCE)
            return
        }
        val context = ConditionContextImpl(sourceId = DEFAULT_SOURCE)
        val attributes = AssiyaAPI.evaluate(owner, parsed, context)
        val patch = AttributeSourcePatch(
            sourceId = DEFAULT_SOURCE,
            priority = config.DEFAULT_ATTRIBUTES_PRIORITY,
            lifeCycle = AttributeSourceLifecycle.Stable,
            attributes = attributes
        )

        AssiyaAPI.addAttribute(assiyaSession, patch)
    }

    fun submit(vararg actions: AttributeEngineAction) {
        engine.push(*actions)
    }

    override fun close() {
        synchronized(assiyaSession) {
            if (isClosed) return
            isClosed = true
        }
        engine.close()
    }

    companion object {

        const val DEFAULT_SOURCE = "assiya:default-attributes"

    }

}
