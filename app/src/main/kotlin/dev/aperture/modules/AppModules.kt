package dev.aperture.modules

import dev.aperture.api.MiniException
import dev.aperture.api.MiniModule
import dev.aperture.core.AMiniCompiler
import dev.aperture.storage.AppStore
import java.io.File

/** Loads modules from the running app's source directory. */
class AppModules(private val sources: File, private val compiler: AMiniCompiler) {
    fun load(path: String, from: String): MiniModule {
        val parent = File(from).parentFile
        val relative = (if (parent == null) File(path) else File(parent, path))
            .normalize().path.replace('\\', '/')
        if (!AppStore.validSourceName(relative)) throw MiniException("Invalid module name: " + path)
        val file = File(sources, relative)
        val source = file.inputStream().use { AppStore.readText(it) }
        return MiniModule(relative, compiler.compile(source))
    }
}
