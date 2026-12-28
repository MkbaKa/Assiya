package github.mkbaka.assiya.platform.bukkit.internal.feature

import github.mkbaka.assiya.common.engine.AttributeUpdateContext
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.engine.state.AttributeEngineState
import github.mkbaka.assiya.platform.bukkit.api.handler.processor.UpdateProcessor

// Pre 中的脚本按原入口创建处理器. 引用只存活到本轮发布, 取消或失败为止.
internal class BukkitUpdateContext(draft: AttributeEngineState) : AttributeUpdateContext(draft) {

    private var processor: UpdateProcessor? = null
    private var finished = false

    fun bind(processor: UpdateProcessor) {
        if (!finished) this.processor = processor
    }

    fun committed(snapshot: AttributeEngineSnapshot) {
        val current = processor
        release()
        current?.committed(snapshot)
    }

    fun release() {
        finished = true
        processor = null
    }

}
