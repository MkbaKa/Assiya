package github.mkbaka.assiya.platform.bukkit.internal.feature

import github.mkbaka.assiya.common.engine.AttributeUpdateContext
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.engine.state.AttributeEngineState

// Pre 中的脚本按原入口创建处理器. 引用只存活到本轮发布, 取消或失败为止.
internal class BukkitUpdateContext(draft: AttributeEngineState) : AttributeUpdateContext(draft) {

    private var onCommit: ((AttributeEngineSnapshot) -> Unit)? = null
    private var finished = false

    fun bind(onCommit: (AttributeEngineSnapshot) -> Unit) {
        if (!finished) this.onCommit = onCommit
    }

    fun committed(snapshot: AttributeEngineSnapshot) {
        val current = onCommit
        release()
        current?.invoke(snapshot)
    }

    fun release() {
        finished = true
        onCommit = null
    }

}
