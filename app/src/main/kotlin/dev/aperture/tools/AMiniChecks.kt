package dev.aperture.tools

import dev.aperture.api.MiniHost
import dev.aperture.core.AMiniCompiler
import dev.aperture.runtime.MiniVm
import java.io.File

/** Headless checks for the compiler, VM and counter's GUI event handling. */
object AMiniChecks {
    @JvmStatic
    fun verify(seed: String, counterSource: String) {
        val compiler = AMiniCompiler(seed)
        val output = mutableListOf<Any?>()
        val console = object : MiniHost {
            override fun output(value: Any?) { output.add(value) }
        }
        MiniVm(console).run(compiler.compile("set n to 2\nsay n + 3"))
        check(output == listOf(5L)) { "Unexpected arithmetic output: " + output }

        val events = listOf(2L, 2L, 3L, 2L, 4L).iterator()
        val updates = mutableListOf<String>()
        var closed = false
        val gui = object : MiniHost {
            override fun guiWindow(title: String, width: Int, height: Int) = 1L
            override fun guiWidget(window: Long, spec: Map<*, *>) {}
            override fun guiNextEvent(window: Long): Map<*, *> =
                mapOf("type" to "widget", "id" to events.next())
            override fun guiAction(window: Long, action: String, options: Map<*, *>): Any? {
                updates.add(options["value"] as String)
                return null
            }
            override fun guiClose(window: Long) { closed = true }
        }
        MiniVm(gui).run(compiler.compile(counterSource))
        check(updates == listOf("Count: 1", "Count: 2", "Count: 0", "Count: 1")) {
            "Unexpected counter updates: " + updates
        }
        check(closed) { "Counter did not close" }
    }

    /** Run on a JVM with paths to compiler.amb and counter.mini as arguments. */
    @JvmStatic
    fun main(args: Array<String>) {
        require(args.size == 2) { "Expected compiler.amb and counter.mini paths" }
        verify(File(args[0]).readText(), File(args[1]).readText())
        println("A Mini compiler and counter checks passed")
    }
}
