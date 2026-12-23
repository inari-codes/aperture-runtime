package dev.aperture.tools

import android.content.Context
import dev.aperture.api.MiniHost
import dev.aperture.core.AMiniCompiler
import dev.aperture.modules.AppModules
import dev.aperture.runtime.MiniVm
import dev.aperture.storage.AppStore

/** Optional debug check. Run on a worker thread with an Android context. */
object StorageChecks {
    @JvmStatic
    fun verify(context: Context) {
        val store = AppStore(context)
        val files = linkedMapOf(
            "main.mini" to "import \"math.mini\" as math\nsay math.twice(21)",
            "math.mini" to "function twice(n)\n    return n * 2\nend"
        )
        val app = store.install("Storage check", files)
        try {
            val reopened = AppStore(context)
            val same = reopened.find(app.id)
            check(reopened.sources(same).size == 2)
            reopened.saveDraft(same, "main.mini", "say 7")
            check(reopened.readDraft(same, "main.mini") == "say 7")
            reopened.saveSource(same, "main.mini", files.getValue("main.mini"))
            reopened.clearDraft(same, "main.mini")
            check(!reopened.hasDraft(same, "main.mini"))
            val seed = context.assets.open("runtime/compiler.amb").bufferedReader().use { it.readText() }
            val compiler = AMiniCompiler(seed)
            val modules = AppModules(reopened.sourceDir(same), compiler)
            val output = mutableListOf<Any?>()
            val host = object : MiniHost {
                override fun loadModule(path: String, from: String) = modules.load(path, from)
                override fun output(value: Any?) { output.add(value) }
            }
            MiniVm(host).run(compiler.compile(reopened.readSource(same, "main.mini")), "main.mini")
            check(output == listOf(42L)) { output.toString() }
        } finally {
            store.delete(app)
        }
    }
}
