package github.mkbaka.assiya.platform.bukkit.internal.script.impl.groovy

import github.mkbaka.assiya.platform.bukkit.internal.script.Script
import github.mkbaka.assiya.platform.bukkit.api.attribute.Attribute
import github.mkbaka.assiya.platform.bukkit.api.handler.BukkitProcessor
import github.mkbaka.assiya.platform.bukkit.internal.script.ScriptEngineAdapter
import github.mkbaka.bukkitksp.annotation.CustomTask
import groovy.lang.Binding
import groovy.lang.GroovyObject
import groovy.lang.GroovyShell
import org.codehaus.groovy.control.CompilerConfiguration
import org.codehaus.groovy.runtime.InvokerHelper
import java.io.File
import java.lang.invoke.MethodHandles
import java.lang.reflect.Modifier
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import groovy.lang.Script as GroovyScriptBase

object GroovyEngineAdapter : ScriptEngineAdapter {

    // 只有明确选择静态分派且无重载的方法才可以跳过 Groovy 的动态解析。
    @Target(AnnotationTarget.FUNCTION)
    annotation class DirectDamage

    private val cache = mutableMapOf<String, GroovyArtifact>()

    @Volatile
    private var loader = GroovyScriptClassLoader(javaClass.classLoader)

    @CustomTask(taskId = "reload", priority = 4)
    fun reload() {
        // 清理被删掉的文件
        cache.keys.removeAll { !File(it).isFile }

        // 重载需要使用新的 ClassLoader
        // 不然旧脚本类不会被释放
        val previous = loader
        loader = GroovyScriptClassLoader(javaClass.classLoader)
        previous.close()
    }

    override fun compile(id: String, file: File): Script {
        // 先前解析过的结果
        val cached = cache.remove(file.absolutePath)

        val attributes = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
        // 如果文件没有改动就可以复用之前解析过的字节码
        // 因为 groovy 解析字节码的耗时肥肠滴恐怖
        val artifact = if (cached != null &&
            cached.source.lastModified == attributes.lastModifiedTime() &&
            cached.source.size == attributes.size()
        ) {
            cached
        } else {
            val source = GroovySource.read(file, attributes)
            loader.compile(source)
        }

        cache[file.absolutePath] = artifact

        val mainClass = loader.load(artifact)
        val instance = if (GroovyScriptBase::class.java.isAssignableFrom(mainClass)) {
            InvokerHelper.createScript(mainClass, Binding()).also { it.run() }
        } else {
            // Groovy 编译出的类必然实现 GroovyObject
            mainClass.getDeclaredConstructor().newInstance() as GroovyObject
        }

        return GroovyScript(id, instance)
    }

    override fun eval(content: String, args: Map<String, Any?>): Any? {
        val config = CompilerConfiguration().apply {
            sourceEncoding = "UTF-8"
            targetBytecode = CompilerConfiguration.JDK8
        }
        val shell = GroovyShell(loader, Binding(args.toMutableMap()), config)
        return shell.classLoader.use { shell.evaluate(content) }
    }

    private class GroovyScript(
        override val id: String,
        private val instance: GroovyObject,
    ) : Script {

        private val methods = instance.javaClass.declaredMethods.groupBy { it.name }
        private val direct = methods.values.mapNotNull { candidates ->
            val method = candidates.singleOrNull() ?: return@mapNotNull null
            if (!method.isAnnotationPresent(DirectDamage::class.java) ||
                !Modifier.isPublic(method.modifiers) || !Modifier.isStatic(method.modifiers) ||
                method.returnType != Void.TYPE ||
                !method.parameterTypes.contentEquals(arrayOf(Attribute::class.java, BukkitProcessor::class.java))
            ) return@mapNotNull null
            try {
                method.name to MethodHandles.publicLookup().unreflect(method)
            } catch (_: IllegalAccessException) {
                null
            }
        }.toMap()

        override fun hasFunction(function: String): Boolean {
            return function in methods
        }

        override fun invoke(function: String, vararg args: Any?): Any? {
            val handle = direct[function]
            if (handle != null && args.size == 2 && args[0] is Attribute && args[1] is BukkitProcessor) {
                handle.invokeExact(args[0] as Attribute, args[1] as BukkitProcessor)
                return null
            }
            return instance.invokeMethod(function, args)
        }

    }

}
