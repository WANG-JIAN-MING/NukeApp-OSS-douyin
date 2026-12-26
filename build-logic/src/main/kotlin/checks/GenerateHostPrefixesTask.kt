package checks

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

object HostPrefixesSource {
    fun kotlin(prefixes: List<String>): String = buildString {
        append("// Generated from core/host/host-prefixes.txt.\n")
        append("package io.github.nuke.oss.host.classloader\n\n")
        append("internal val HOST_PREFIXES: List<String> = listOf(")
        append(prefixes.joinToString(", ") { "\"$it\"" })
        append(")\n")
    }
}

/** Generates HOST_PREFIXES for HybridClassLoader from core/host/host-prefixes.txt, the single source. */
abstract class GenerateHostPrefixesTask : DefaultTask() {
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val prefixesFile: RegularFileProperty

    @get:OutputDirectory abstract val kotlinDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val prefixes = BoundaryRules.parseHostPrefixes(prefixesFile.get().asFile.readText())
        val dir = kotlinDir.get().asFile.apply {
            deleteRecursively()
            mkdirs()
        }
        dir.resolve("io/github/nuke/oss/host/classloader/GeneratedHostPrefixes.kt").apply {
            parentFile.mkdirs()
            writeText(HostPrefixesSource.kotlin(prefixes))
        }
    }
}
