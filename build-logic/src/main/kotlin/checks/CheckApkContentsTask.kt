package checks

import com.android.build.api.variant.BuiltArtifactsLoader
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.lang.reflect.Modifier
import java.net.URLClassLoader
import java.util.zip.ZipFile

abstract class CheckApkContentsTask : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val apkFolder: DirectoryProperty

    @get:Internal abstract val artifactsLoader: Property<BuiltArtifactsLoader>

    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val hostPrefixesFile: RegularFileProperty

    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val hostScopeFile: RegularFileProperty

    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    /** The jar of :stub:douyin, and Android, which its signatures mention. */
    @get:Classpath abstract val hostStubs: ConfigurableFileCollection

    @get:OutputFile abstract val marker: RegularFileProperty

    @TaskAction
    fun check() {
        val apk = singleApk(artifactsLoader.get(), apkFolder)
        val entryNames = mutableListOf<String>()
        val classes = mutableListOf<DexClass>()
        val textEntries = mutableMapOf<String, String>()
        val scope = EntryMetadata.parseHostScope(hostScopeFile.get().asFile.readText())
        val metadataPaths = EntryMetadata.apkFiles(scope).keys + BuildId.ASSET
        ZipFile(apk).use { zip ->
            for (entry in zip.entries()) {
                entryNames += entry.name
                if (entry.name in metadataPaths) {
                    textEntries[entry.name] = zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
                }
                if (DEX.matches(entry.name)) {
                    classes += DexClasses.read(zip.getInputStream(entry).use { it.readBytes() })
                }
            }
        }
        val hostPrefixes = BoundaryRules.parseHostPrefixes(hostPrefixesFile.get().asFile.readText())
        val names = classes.map { it.name }
        val violations = ApkContentRules.violations(entryNames, names, hostPrefixes) +
            missingCallbacks(classes, hostPrefixes) +
            ApkContentRules.missingNativeNames(classes) +
            ApkContentRules.entryViolations(entryNames, textEntries, names, scope) +
            ApkContentRules.manifestViolations(mergedManifest.get().asFile.readText())
        if (violations.isNotEmpty()) {
            throw GradleException("Forbidden contents in ${apk.name}:\n" + violations.joinToString("\n") { "  - $it" })
        }
        marker.get().asFile.apply { parentFile.mkdirs() }.writeText("ok\n")
    }

    private fun missingCallbacks(classes: List<DexClass>, hostPrefixes: List<String>): List<String> =
        URLClassLoader(hostStubs.files.map { it.toURI().toURL() }.toTypedArray(), ClassLoader.getPlatformClassLoader()).use { loader ->
            ApkContentRules.missingCallbacks(classes, hostPrefixes) { descriptor ->
                try {
                    Class.forName(descriptor.substring(1, descriptor.length - 1).replace('/', '.'), false, loader)
                        .methods.filter { Modifier.isAbstract(it.modifiers) }.mapTo(HashSet()) { it.name }
                } catch (_: ClassNotFoundException) {
                    null
                }
            }
        }

    private companion object {
        val DEX = Regex("^classes\\d*\\.dex$")
    }
}
