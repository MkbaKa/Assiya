package github.mkbaka.assiya.platform.bukkit.internal.config

import github.mkbaka.assiya.common.formula.Formula
import github.mkbaka.assiya.common.formula.FormulaCompiler
import github.mkbaka.assiya.platform.bukkit.internal.config.loader.FileLoader
import github.mkbaka.assiya.platform.bukkit.api.config.BukkitConfigNode
import github.mkbaka.assiya.platform.bukkit.internal.util.FileUtils
import github.mkbaka.assiya.platform.bukkit.internal.message.MessageType
import github.mkbaka.bukkitksp.annotation.CustomTask
import org.bukkit.Bukkit

object FormulaManager {

    @Volatile private var formulas: Map<String, Formula> = emptyMap()
    internal fun current() = formulas

    val size: Int get() = formulas.size

    fun invoke(id: String, bindings: Map<String, Any?>): Double {
        val formula = formulas[id]
            ?: throw IllegalArgumentException("Formula $id does not exist or failed to compile")
        return formula.invoke(bindings::get)
    }

    @CustomTask(taskId = "reload", priority = 15)
    fun reload() {
        val next = linkedMapOf<String, Formula>()
        // 逐文件读取，不能让宽松加载器吞掉单条错误后发布半张表。
        FileLoader.load("formula") { file ->
            if (file.extension != "yml" && file.extension != "yaml") return@load
            val root = BukkitConfigNode(FileUtils.readYaml(file))
            for (id in root.keys()) {
                check(id !in next) { "Duplicate formula $id" }
                val expression = root.getString(id) ?: error("Formula $id must have an expression")
                next[id] = FormulaCompiler.compile(id, expression)
            }
        }
        check(next.isNotEmpty()) { "No formulas loaded" }
        formulas = java.util.Collections.unmodifiableMap(next)
        MessageType.LOAD_FORMULAS.sendTo(Bukkit.getConsoleSender(), mapOf("count" to size.toString()))
    }
}
