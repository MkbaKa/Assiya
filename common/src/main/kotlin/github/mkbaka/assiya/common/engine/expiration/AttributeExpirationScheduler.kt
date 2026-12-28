package github.mkbaka.assiya.common.engine.expiration

import github.mkbaka.assiya.common.engine.AttributeEngineAction
import github.mkbaka.assiya.common.source.AttributeSourceLifecycle
import github.mkbaka.assiya.common.source.AttributeSourcePatch

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AttributeExpirationScheduler(
    private val scope: CoroutineScope,
    private val channel: SendChannel<AttributeEngineAction>
) {

    // 属性源 -> 过期时间
    private val expireAts = linkedMapOf<String, Long>()

    // 否决后只随其他来源正常到期再检查. 内部失败另设重试时间, 不改原截止时间.
    private val checkedExpiredSources = hashSetOf<String>()
    private val retryAts = hashMapOf<String, Long>()

    private var timerJob: Job? = null
    private var scheduledExpireAt: Long? = null

    // 临时源是否变动
    private var dirty = false

    fun bind(patch: AttributeSourcePatch) {
        val lifecycle = patch.lifeCycle
        if (lifecycle is AttributeSourceLifecycle.Temporary) {
            checkedExpiredSources.remove(patch.sourceId)
            retryAts.remove(patch.sourceId)
            expireAts[patch.sourceId] = System.currentTimeMillis() + lifecycle.duration.inWholeMilliseconds
            dirty = true
        } else {
            unbind(patch.sourceId)
        }
    }

    fun unbind(sourceId: String) {
        checkedExpiredSources.remove(sourceId)
        retryAts.remove(sourceId)
        if (expireAts.remove(sourceId) != null) {
            dirty = true
        }
    }

    fun expiredSourceIds(): List<String> = expiredSourceIds(System.currentTimeMillis())

    internal fun expiredSourceIds(now: Long): List<String> {
        timerJob?.cancel()
        timerJob = null
        scheduledExpireAt = null
        dirty = true

        val hasNewExpiration = expireAts.any { (id, expireAt) ->
            expireAt <= now && id !in checkedExpiredSources && id !in retryAts
        }
        val expired = arrayListOf<String>()
        for ((sourceId, expireAt) in expireAts) {
            if (!hasNewExpiration && sourceId in checkedExpiredSources) continue
            if ((retryAts[sourceId] ?: expireAt) > now) continue
            retryAts.remove(sourceId)
            expired += sourceId
            checkedExpiredSources += sourceId
        }
        return expired
    }

    internal fun retry(sourceIds: Set<String>) {
        val retryAt = System.currentTimeMillis() + RETRY_DELAY_MILLIS
        for (sourceId in sourceIds) {
            if (checkedExpiredSources.remove(sourceId)) {
                retryAts[sourceId] = retryAt
                dirty = true
            }
        }
    }

    fun reschedule() {
        if (!dirty) return
        dirty = false

        var next: Long? = null
        for ((sourceId, expireAt) in expireAts) {
            if (sourceId in checkedExpiredSources) continue
            val checkAt = retryAts[sourceId] ?: expireAt
            if (next == null || checkAt < next) next = checkAt
        }
        // 符合条件说明没有持续时间更短的临时源
        // 等最短源过期自己发 expire 到队列
        if (next == scheduledExpireAt && timerJob?.isActive == true) {
            return
        }

        timerJob?.cancel()
        scheduledExpireAt = next
        // 没有尚待检查的来源时停止计时, 已取消删除的到期来源仍保留在表中.
        if (next == null) {
            timerJob = null
            return
        }

        val delayMillis = (next - System.currentTimeMillis()).coerceAtLeast(0L)
        // timerJob 只管持续时间最短的源
        timerJob = scope.launch {
            delay(delayMillis)
            channel.send(AttributeEngineAction.CheckExpiration)
        }
    }

    private companion object {
        const val RETRY_DELAY_MILLIS = 1_000L
    }

}
