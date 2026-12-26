package checks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoundaryRulesTest {
    private val host = listOf("com.ss.", "com.bytedance.")
    private fun dep(configuration: String, notation: String) = DeclaredDependency(configuration, notation)
    private fun deps(module: String, vararg d: DeclaredDependency) = BoundaryRules.dependencyViolations(module, d.toList())

    @Test fun allowedDependenciesPass() =
        assertEquals(emptyList<String>(), deps(":query", dep("api", ":core:runtime"), dep("implementation", ":core:host")))

    @Test fun featureMustNotReachCapabilityImpl() {
        val v = deps(":feature", dep("implementation", ":capability:impl"))
        assertTrue(v.single().contains(":feature") && v.single().contains(":capability:impl"))
    }

    @Test fun stubOnlyThroughCompileOnly() {
        assertEquals(emptyList<String>(), deps(":core:host", dep("compileOnly", ":stub:douyin")))
        assertEquals(1, deps(":core:host", dep("implementation", ":stub:douyin")).size)
    }

    @Test fun frameworkApisOnlyCompileOnlyInLoader() {
        assertEquals(emptyList<String>(), deps(":core:loader", dep("compileOnly", "de.robv.android.xposed:api"), dep("compileOnly", "io.github.libxposed:api")))
        assertEquals(1, deps(":core:loader", dep("implementation", "io.github.libxposed:api")).size)
        assertEquals(1, deps(":app", dep("compileOnly", "de.robv.android.xposed:api")).size)
    }

    @Test fun testConfigurationsAreIgnored() =
        assertEquals(emptyList<String>(), deps(":feature", dep("testImplementation", ":capability:impl")))

    @Test fun appMayDependOnEveryModule() {
        val all = (BoundaryRules.ALLOWED.keys - ":app" - ":stub:douyin").map { dep("implementation", it) } + dep("compileOnly", ":stub:douyin")
        assertEquals(emptyList<String>(), BoundaryRules.dependencyViolations(":app", all))
    }

    @Test fun unknownModuleFails() = assertTrue(deps(":newmodule").single().contains("BoundaryRules.ALLOWED"))

    @Test fun frameworkImportsOnlyInLoader() {
        val src = "package a\nimport de.robv.android.xposed.XposedBridge\n"
        assertEquals(1, BoundaryRules.importViolations(":core:host", true, host, "A.kt", src).size)
        assertEquals(emptyList<String>(), BoundaryRules.importViolations(":core:loader", false, host, "A.kt", src))
    }

    @Test fun hostImportsNeedStub() {
        val src = "import com.ss.android.ugc.aweme.app.AwemeApplication\nimport com.bytedance.app.AppRuntime as Runtime\n"
        assertEquals(2, BoundaryRules.importViolations(":capability:api", false, host, "B.kt", src).size)
        assertEquals(emptyList<String>(), BoundaryRules.importViolations(":capability:impl", true, host, "B.kt", src))
    }

    @Test fun javaStaticImportsAreChecked() = assertEquals(1,
        BoundaryRules.importViolations(":query", false, host, "C.java", "import static de.robv.android.xposed.XposedHelpers.findClass;\n").size)

    @Test fun usesStubFollowsCompileOnlyDeclaration() {
        assertTrue(BoundaryRules.usesStub(":ui", listOf(dep("compileOnly", ":stub:douyin"))))
        assertFalse(BoundaryRules.usesStub(":mcp", emptyList()))
        assertTrue(BoundaryRules.usesStub(":stub:douyin", emptyList()))
    }

    @Test fun hostPrefixFileSkipsCommentsAndBlanks() =
        assertEquals(listOf("com.ss.", "com.bytedance."), BoundaryRules.parseHostPrefixes("# c\n\ncom.ss.\r\ncom.bytedance.\n"))
}
