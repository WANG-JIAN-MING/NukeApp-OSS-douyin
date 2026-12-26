package checks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryMetadataTest {
    private val text = "# c\npackage=com.ss.android.ugc.aweme\nexcluded=sandboxed_process,isolated\n"
    private val scope = EntryMetadata.parseHostScope(text)

    @Test fun parsesScope() = assertEquals(
        HostScopeSpec("com.ss.android.ugc.aweme", listOf("sandboxed_process", "isolated")), scope)

    @Test fun rejectsWhatBeginsNoProcessName() {
        for (wrong in listOf("", "a,", "a, b", "a.b:c")) {
            val e = assertThrows(IllegalArgumentException::class.java) { EntryMetadata.parseHostScope("package=a.b\nexcluded=$wrong\n") }
            assertTrue(e.message!!.startsWith("Not the beginning"))
        }
    }

    @Test fun rejectsMissingKey() {
        val e = assertThrows(IllegalArgumentException::class.java) { EntryMetadata.parseHostScope("package=a.b\n") }
        assertTrue(e.message!!.contains("excluded"))
    }

    @Test fun apkFiles() = assertEquals(mapOf(
        "assets/xposed_init" to "io.github.nuke.oss.loader.xposed82.Xposed82Entry\n",
        "META-INF/xposed/java_init.list" to "io.github.nuke.oss.loader.libxposed102.Libxposed102Entry\n",
        "META-INF/xposed/module.prop" to "minApiVersion=102\ntargetApiVersion=102\nstaticScope=true\nautoHotReload=false\n",
        "META-INF/xposed/scope.list" to "com.ss.android.ugc.aweme\n",
    ), EntryMetadata.apkFiles(scope))

    @Test fun moduleProp() = assertEquals(
        "id=io.github.nuke.oss\nname=NukeApp-OSS\nversion=1.2\nversionCode=3\nauthor=dartcv\ndescription=Zygisk module for Douyin\n",
        EntryMetadata.moduleProp("1.2", "3"))

    @Test fun scopeResourceIsAnArrayNotAStringArray() {
        val xml = EntryMetadata.scopeResourceXml(scope)
        assertTrue(xml.contains("<array name=\"xposed_scope\">") && xml.contains("<item>com.ss.android.ugc.aweme</item>"))
        assertTrue(StringRules.checkForeignResources(mapOf("app/x.xml" to xml)).isEmpty())
    }

    @Test fun hostScopeKotlin() = assertTrue(EntryMetadata.hostScopeKotlin(scope).contains(
        "HostScope(\"com.ss.android.ugc.aweme\", setOf(\"sandboxed_process\", \"isolated\"))"))
}
