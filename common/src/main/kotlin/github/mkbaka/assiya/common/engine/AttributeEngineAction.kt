package github.mkbaka.assiya.common.engine

import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.source.AttributeSourceLifecycle
import github.mkbaka.assiya.common.source.AttributeSourcePatch
import github.mkbaka.assiya.common.source.AttributeValue
import kotlinx.coroutines.CompletableDeferred
import java.util.Collections

/**
 * 消息类型
 */
interface AttributeEngineAction {

    data class UpdateSource(
        val patch: AttributeSourcePatch
    ) : AttributeEngineAction

    /**
     * 当 sourceId 已存在时
     *      若 priority 不为 null 则覆盖旧值
     *          若为 null 则使用旧值
     *      lifeCycle 不为 null 同理
     *
     * 当 sourceId 不存在时 若 create = false 则不做任何操作
     *      反之等价于 UpdateSource 创建新来源
     */
    data class ModifySource(
        val sourceId: String,
        val attributes: Map<String, AttributeValue<*>>,
        val priority: Int? = null,
        val create: Boolean = false,
        val lifeCycle: AttributeSourceLifecycle? = null
    ) : AttributeEngineAction

    data class RemoveSource(val sourceId: String) : AttributeEngineAction

    data class Refresh(
        val triggerEvent: Boolean = true,
        val reply: CompletableDeferred<AttributeEngineSnapshot>? = null
    ) : AttributeEngineAction {
        private var ticket: Ticket? = null

        fun guardedBy(ticket: Ticket) = copy().also { it.ticket = ticket }

        internal fun checkTicket() {
            if (ticket?.valid == false) throw Superseded()
        }

        internal fun commit(publish: () -> Unit) {
            val guard = ticket
            if (guard == null) publish() else guard.commit(publish)
        }
    }

    class Superseded : IllegalStateException("Superseded equipment update")

    // 只在最后一次替换快照引用时持有监视器，解析、合并和监听器都在外面。
    class Ticket {
        @Volatile var valid = true
            private set

        @Synchronized fun invalidate() { valid = false }

        @Synchronized internal fun commit(publish: () -> Unit) {
            if (!valid) throw Superseded()
            publish()
        }
    }

    data object CheckExpiration : AttributeEngineAction

    data class Batch(
        val actions: List<AttributeEngineAction>
    ) : AttributeEngineAction

}

private class FrozenValues(private val data: Map<String, AttributeValue<*>>) : AbstractMap<String, AttributeValue<*>>() {
    override val entries get() = data.entries
    override fun get(key: String) = data[key]
    override val keys get() = data.keys
    override val values get() = data.values
}

internal fun Map<String, AttributeValue<*>>.freezeValues(): Map<String, AttributeValue<*>> {
    if (this is FrozenValues) return this
    val frozen = LinkedHashMap<String, AttributeValue<*>>(size)
    for ((id, value) in this) {
        require(id == value.attributeId) { "Mismatched attribute key: $id" }
        frozen[id] = value.frozen()
    }
    return FrozenValues(Collections.unmodifiableMap(frozen))
}

private fun <T : Any> AttributeValue<T>.frozen(): AttributeValue<T> {
    val safe = status.frozen()
    return if (safe === status) this else copy(status = safe)
}

internal fun AttributeEngineAction.freeze(): AttributeEngineAction = when (this) {
    is AttributeEngineAction.Batch -> AttributeEngineAction.Batch(buildList {
        for (child in actions) {
            val frozen = child.freeze()
            if (frozen is AttributeEngineAction.Batch) addAll(frozen.actions) else add(frozen)
        }
    })
    is AttributeEngineAction.UpdateSource -> copy(patch = patch.copy(attributes = patch.attributes.freezeValues()))
    is AttributeEngineAction.ModifySource -> copy(attributes = attributes.freezeValues())
    else -> this
}
