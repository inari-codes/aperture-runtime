package dev.aperture.core

import dev.aperture.api.MiniException
import dev.aperture.api.MiniHost
import dev.aperture.api.MiniLimits
import dev.aperture.runtime.MiniVm

/** Runs A Mini's self-hosted compiler from its bootstrapped bytecode. */
class AMiniCompiler(private val seed: String) {
    fun compile(source: String): String {
        var bytecode: String? = null
        val host = object : MiniHost {
            override fun environment(name: String, default: String): String =
                if (name == "AMINI_SOURCE") source else default

            override fun output(value: Any?) {
                bytecode = value as? String ?: throw MiniException("Compiler returned non-text output")
            }
        }
        MiniVm(host, MiniLimits(maxSteps = 50_000_000)).run(seed, "runtime/compiler.amb")
        return bytecode ?: throw MiniException("Compiler produced no bytecode")
    }
}
