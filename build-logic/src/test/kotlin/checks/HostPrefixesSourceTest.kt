package checks

import org.junit.Assert.assertTrue
import org.junit.Test

class HostPrefixesSourceTest {
    @Test fun rendersAListConstant() = assertTrue(HostPrefixesSource.kotlin(listOf("com.ss.", "com.bytedance.")).contains(
        "internal val HOST_PREFIXES: List<String> = listOf(\"com.ss.\", \"com.bytedance.\")"))
}
