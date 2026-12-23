package dev.aperture.runtime

import android.app.Activity
import android.widget.Toast
import dev.aperture.api.LanguageBackend
import dev.aperture.api.MiniHost
import dev.aperture.api.MiniModule
import dev.aperture.core.AMiniCompiler
import dev.aperture.modules.AppModules
import dev.aperture.ui.AndroidMiniHost
import java.io.File

/** Runs A Mini with the source and data directories of one installed app. */
class AMiniBackend(
    private val activity: Activity,
    private val sources: File,
    data: File
) : LanguageBackend {
    @Volatile private var closed = false
    private val androidHost = AndroidMiniHost(activity, storageRoot = data, onOutput = { value ->
        activity.runOnUiThread(object : Runnable {
            override fun run() {
                if (!closed && !activity.isFinishing) {
                    Toast.makeText(activity, value.toString(), Toast.LENGTH_SHORT).show()
                }
            }
        })
    })
    private val compiler by lazy {
        val seed = activity.assets.open("runtime/compiler.amb")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        AMiniCompiler(seed)
    }
    private val modules by lazy { AppModules(sources, compiler) }
    private val host = object : MiniHost by androidHost {
        override fun loadModule(path: String, from: String): MiniModule = modules.load(path, from)
    }

    override fun run(source: String, identity: String) {
        val bytecode = compiler.compile(source)
        if (!closed) MiniVm(host).run(bytecode, identity)
    }

    override fun close() {
        closed = true
        androidHost.dispose()
    }
}
