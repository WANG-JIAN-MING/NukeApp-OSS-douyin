package io.github.nuke.oss.host.reflect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class MembersTest {
    interface Named {
        fun label(): Any = "default"
    }

    open class Base {
        private val hidden = 7
        private fun secret() = "base"
        open fun id(): Any = "base"
    }

    class Child : Base(), Named {
        @JvmField val open: String? = null
        override fun id(): String = "child"
        fun id(prefix: String) = prefix
        fun fails(): Unit = throw IllegalStateException("host")
    }

    private val child = Child()

    @Test fun findsPrivateInheritedAndOverriddenMembers() {
        assertEquals("base", Members.call(child, "secret"))
        assertEquals("child", Members.call(child, "id"))
        assertEquals("default", Members.call(child, "label"))
        assertEquals(7, Members.fieldOrNull(child, "hidden"))
        repeat(2) { assertEquals("remembered", "child", Members.call(child, "id")) }
    }

    @Test fun missingMembers() {
        assertEquals("${Child::class.java.name}.none()", assertThrows(NoSuchMethodException::class.java) { Members.call(child, "none") }.message)
        assertNull(Members.callOrNull(child, "none"))
        assertEquals("child", Members.callOrNull(child, "id"))
        assertNull(Members.fieldOrNull(child, "none"))
        assertNull(Members.fieldOrNull(child, "open"))
    }

    @Test fun theHostsOwnErrorComesThrough() {
        assertEquals("host", assertThrows(IllegalStateException::class.java) { Members.call(child, "fails") }.message)
    }
}
