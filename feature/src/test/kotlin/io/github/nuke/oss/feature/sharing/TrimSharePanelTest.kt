package io.github.nuke.oss.feature.sharing

import io.github.nuke.oss.feature.FakeScope
import io.github.nuke.oss.feature.sharing.TrimSharePanel.ShareAction
import io.github.nuke.oss.query.defs.ShareQueries
import org.junit.Assert.assertEquals
import org.junit.Test

@Suppress("unused", "PropertyName", "FunctionName", "UNUSED_PARAMETER")
class TrimSharePanelTest {
    private class Action(private val id: String) {
        private fun LJIIIZ(): String = id
    }

    private class Item(@JvmField val LIZ: Any?)

    private class Panel {
        fun show(items: MutableList<Any?>) = Unit
    }

    private val show = Panel::class.java.declaredMethods.single { it.name == "show" }
    private val scope = FakeScope(lists = mapOf(ShareQueries.ShowActions to listOf(show)))

    private fun shown(vararg items: Any?): List<Any?> {
        var shown: List<Any?> = emptyList()
        scope.call(show, mutableListOf(*items)) { shown = it[0] as List<Any?>; null }
        return shown
    }

    @Test fun chosenActionsAreGone() {
        scope.values[TrimSharePanel.hidden] = setOf(ShareAction.REPORT, ShareAction.DOU_PLUS)
        scope.install(TrimSharePanel)
        val rest = arrayOf(Item(Action("copy")), Item(null), Item("no action"), null, "no item")
        assertEquals(rest.toList(), shown(Item(Action("report")), *rest, Item(Action("dou_plus"))))
    }

    @Test fun nothingChosenLeavesTheListAlone() {
        scope.install(TrimSharePanel)
        val report = Item(Action("report"))
        // A list that cannot be changed: the Hook must not even try.
        var seen: Any? = null
        val items = java.util.Collections.unmodifiableList(listOf(report))
        scope.call(show, items) { seen = it[0]; null }
        assertEquals(items, seen)
    }

    @Test fun aNewChoiceCountsAtOnce() {
        scope.install(TrimSharePanel)
        val report = Item(Action("report"))
        assertEquals(listOf(report), shown(report))
        scope.values[TrimSharePanel.hidden] = setOf(ShareAction.REPORT)
        assertEquals(emptyList<Any?>(), shown(report))
    }
}
