package checks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkContentRulesTest {
    private val host = listOf("com.ss.", "com.bytedance.")
    private fun classes(vararg c: String) = ApkContentRules.violations(listOf("classes.dex"), c.toList(), host)

    @Test fun ownAndKotlinClassesPass() =
        assertEquals(emptyList<String>(), classes("Lnk/a;", "Lkotlin/Unit;", "Lio/github/nuke/oss/X;"))
    @Test fun bannedLibrariesFailOncePerPrefix() = assertEquals(5, classes(
        "Landroidx/core/A;", "Landroidx/core/B;", "Lkotlinx/coroutines/C;", "Lokhttp3/D;", "Lcom/google/gson/E;", "Lorg/lsposed/hiddenapibypass/F;").size)
    @Test fun frameworkAndHostClassesFail() = assertEquals(4, classes(
        "Lde/robv/android/xposed/XposedBridge;", "Lio/github/libxposed/api/XposedModule;", "Lcom/ss/android/ugc/aweme/app/AwemeApplication;", "Lcom/bytedance/app/AppRuntime;").size)
    @Test fun kotlinLeftoversFail() = assertEquals(4, ApkContentRules.violations(listOf(
        "kotlin/collections/collections.kotlin_builtins", "META-INF/core_release.kotlin_module", "DebugProbesKt.bin",
        "META-INF/androidx.core_core.version", "classes.dex"), emptyList(), host).size)
    @Test fun kspReportsFail() = assertEquals(2, ApkContentRules.violations(
        listOf("catalog.json", "required-strings.txt", "assets/catalog.json"), emptyList(), host).size)
    @Test fun hostPrefixesBecomeDescriptors() =
        assertEquals(listOf("Lcom/ss/", "Lcom/bytedance/"), ApkContentRules.descriptorPrefixes(listOf("com.ss.", "com.bytedance.")))

    @Test fun callbacksOfTheHostKeepTheirMethods() {
        fun check(vararg c: DexClass) = ApkContentRules.missingCallbacks(c.toList(), host) { if (it == "Lcom/ss/I;") setOf("onResult") else null }
        fun merged(vararg methods: String, i: String = "Lcom/ss/I;", parent: String? = null, abstract: Boolean = false) =
            DexClass("Lnk/a;", parent, abstract, listOf("Lkotlin/Function;", i), methods.toList())
        assertEquals(emptyList<String>(), check(merged("invoke", "onResult")))
        assertEquals("a merged lambda has other methods", 1, check(merged("invoke")).size)
        assertEquals(emptyList<String>(), check(merged(parent = "Lnk/b;"), DexClass("Lnk/b;", null, true, emptyList(), listOf("onResult"))))
        assertEquals(emptyList<String>(), check(merged(abstract = true)))
        assertEquals(emptyList<String>(), check(merged(i = "Ljava/lang/Runnable;")))
        assertEquals(1, check(merged("x", i = "Lcom/bytedance/Unknown;")).size)
    }

    private val scope = HostScopeSpec("com.ss.android.ugc.aweme", listOf("com.ss.android.ugc.aweme"))
    private val entryClasses = EntryMetadata.CLASSES.map { "L${it.replace('.', '/')};" }
    private fun metadataFiles() = EntryMetadata.apkFiles(scope) + (BuildId.ASSET to "0.1.0+1-0123456789ab\n") +
        EntryMetadata.INSTALLER_FILES.associateWith { "x" }

    @Test fun completeEntryMetadataPasses() {
        val files = metadataFiles()
        assertEquals(emptyList<String>(), ApkContentRules.entryViolations(files.keys.toList(), files, entryClasses, scope))
    }

    @Test fun missingOrWrongMetadataFailsByPath() {
        val files = metadataFiles() - "META-INF/xposed/java_init.list" + ("META-INF/xposed/scope.list" to "other\n")
        val v = ApkContentRules.entryViolations(files.keys.toList(), files, entryClasses, scope)
        assertEquals(2, v.size)
        assertTrue(v.any { "java_init.list" in it })
        assertTrue(v.any { "scope.list" in it })
    }

    @Test fun missingEntryClassFails() {
        val files = metadataFiles()
        assertTrue(ApkContentRules.entryViolations(files.keys.toList(), files, entryClasses.drop(1), scope).single().contains("Xposed82Entry"))
    }

    @Test fun missingInstallerFilesFail() {
        for (path in listOf("module.prop", "customize.sh", "zygisk/arm64-v8a")) {
            val files = metadataFiles() - path
            assertTrue(ApkContentRules.entryViolations(files.keys.toList(), files, entryClasses, scope).single().endsWith(path))
        }
    }

    @Test fun namesForNativeCodeMustStay() {
        val classes = EntryMetadata.NATIVE_NAMES.map { (type, methods) -> DexClass("L${type.replace('.', '/')};", null, false, emptyList(), emptyList(), methods) }
        assertEquals(emptyList<String>(), ApkContentRules.missingNativeNames(classes))
        assertEquals(1, ApkContentRules.missingNativeNames(classes.drop(1)).size)
        val renamed = DexClass(classes[0].name, null, false, emptyList(), emptyList(), listOf("a"))
        assertTrue(ApkContentRules.missingNativeNames(classes.drop(1) + renamed).single().contains("bootstrap"))
    }

    @Test fun missingBuildIdFails() {
        val files = metadataFiles() - BuildId.ASSET
        assertTrue(ApkContentRules.entryViolations(files.keys.toList(), files, entryClasses, scope).single().contains("build-id"))
    }

    @Test fun blankBuildIdFails() {
        val files = metadataFiles() + (BuildId.ASSET to "\n")
        assertTrue(ApkContentRules.entryViolations(files.keys.toList(), files, entryClasses, scope).single().contains("build-id"))
    }

    private fun manifest(vararg metaData: String) = """<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="io.github.nuke.oss">
    <application android:label="@string/app_name">
        ${metaData.joinToString("\n        ")}
    </application>
</manifest>
"""
    private val goodMetaData = arrayOf(
        """<meta-data android:name="xposedmodule" android:value="true" />""",
        """<meta-data android:name="xposedminversion" android:value="82" />""",
        """<meta-data android:name="xposeddescription" android:value="@string/module_description" />""",
        """<meta-data android:name="xposedscope" android:resource="@array/xposed_scope" />""",
    )

    @Test fun completeManifestMetaDataPasses() =
        assertEquals(emptyList<String>(), ApkContentRules.manifestViolations(manifest(*goodMetaData)))

    @Test fun missingOrRetargetedManifestMetaDataFailsByName() {
        val v = ApkContentRules.manifestViolations(manifest(
            goodMetaData[1], goodMetaData[2],
            """<meta-data android:name="xposedscope" android:resource="@array/other" />""",
        ))
        assertEquals(2, v.size)
        assertTrue(v.any { "xposedmodule" in it })
        assertTrue(v.any { "xposedscope" in it })
    }
}
