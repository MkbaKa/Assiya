package github.mkbaka.assiya.platform.bukkit.internal.config

import github.mkbaka.assiya.common.formula.Formula
import github.mkbaka.assiya.common.formula.FormulaCompiler
import github.mkbaka.assiya.platform.bukkit.internal.config.loader.FileLoader
import github.mkbaka.assiya.platform.bukkit.internal.message.MessageType
import github.mkbaka.bukkitksp.annotation.CustomTask
import org.bukkit.Bukkit
import java.util.Collections

object FormulaManager {

    @Volatile
    private var formulas: Map<String, Formula> = emptyMap()

    val size: Int get() = formulas.size

    fun invoke(id: String, bindings: Map<String, Any?>): Double {
        val formula = formulas[id]
            ?: throw IllegalArgumentException("Formula $id does not exist or failed to compile")
        return formula.invoke(bindings::get)
    }

    @CustomTask(taskId = "reload", priority = 15)
    fun reload() {
        val loaded = hashMapOf<String, Formula>()
        FileLoader.load("formula") { id, root ->
            val expression = root.getString(id) ?: error("Formula $id must have an expression")
            loaded[id] = FormulaCompiler.compile(id, expression)
        }
        formulas = Collections.unmodifiableMap(loaded)
        MessageType.LOAD_FORMULAS.sendTo(Bukkit.getConsoleSender(), mapOf("count" to loaded.size.toString()))
    }
}
