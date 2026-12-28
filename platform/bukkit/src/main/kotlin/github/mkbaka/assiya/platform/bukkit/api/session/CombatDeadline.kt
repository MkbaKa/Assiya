package github.mkbaka.assiya.platform.bukkit.api.session

/**
 * 只在玩家所属线程更新. 续期可改变截止时间, 已经提交的唤醒时间不变.
 * 先对 Int tick 作差, 跨过有符号边界时仍能得到窗口内的剩余 tick.
 */
internal class CombatDeadline(tick: Int?, duration: Long) {

    private var wakeAt = if (tick != null && duration in 1L..Int.MAX_VALUE.toLong()) {
        tick + duration.toInt()
    } else {
        null
    }
    private var expiresAt = wakeAt

    fun renew(tick: Int?, duration: Long): Boolean {
        val wake = wakeAt ?: return false
        if (tick == null || duration !in 1L..Int.MAX_VALUE.toLong()) return false
        if (duration < wake - tick) return false
        expiresAt = tick + duration.toInt()
        return true
    }

    fun remaining(tick: Int?): Long {
        val deadline = expiresAt ?: return 0L
        if (tick == null) return 0L
        wakeAt = deadline
        return (deadline - tick).coerceAtLeast(0).toLong()
    }

}
