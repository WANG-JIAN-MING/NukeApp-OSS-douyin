package io.github.nuke.oss.feature.api.runtime

import android.app.Activity
import io.github.nuke.oss.feature.api.FeatureDescriptor
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.host.ui.Screen
import io.github.nuke.oss.query.QueryStore
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.ProcessKind
import io.github.nuke.oss.runtime.annotation.Stage
import io.github.nuke.oss.runtime.config.FeatureSettings
import io.github.nuke.oss.runtime.config.ModuleConfig
import io.github.nuke.oss.runtime.diagnostics.FailurePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SurroundingsTest {
    private val posted = ArrayList<Pair<Long, () -> Unit>>()
    private val work = ArrayList<() -> Unit>()
    private val toasts = ArrayList<String>()
    private val listeners = ArrayList<(Activity, Boolean) -> Unit>()
    private val failures = ArrayList<Pair<String, FailurePhase>>()
    private val events = ArrayList<String>()
    private var enabled = true
    private var isRunAtOnce = false

    private val surroundings = object : Surroundings {
        override val screen = object : Screen {
            override val activity: Activity? = null
            override fun toast(text: String) = Unit.also { toasts += text }
            override fun post(delayMs: Long, action: () -> Unit): () -> Unit {
                val task = delayMs to action
                if (isRunAtOnce) action() else posted += task
                return { posted -= task }
            }
            override fun listen(change: (Activity, Boolean) -> Unit): () -> Unit {
                listeners += change
                return { listeners -= change }
            }
        }
        override fun folder(id: String) = File("/features/$id")
        override fun background(action: () -> Unit) = Unit.also { work += action }
    }

    private lateinit var scope: FeatureScope
    private val entry = object : FeatureEntry {
        override fun FeatureScope.install() {
            scope = this
        }
    }
    private val manager = FeatureManager(
        listOf(FeatureDescriptor("a.x", Category.OTHER, Stage.EARLY, listOf(ProcessKind.MAIN), true, emptyList(), { entry }, { emptyList() })),
        ProcessKind.MAIN, false, { CountingHooks() }, { ModuleConfig(1, emptyMap(), mapOf("a.x" to FeatureSettings(enabled, emptyMap()))) },
        QueryStore(emptyList(), javaClass.classLoader!!), NoContracts, surroundings, { id, phase, _ -> failures += id to phase },
    )

    init {
        manager.install(Stage.EARLY)
    }

    private fun close() {
        enabled = false
        manager.configChanged()
        assertTrue(scope.isClosed)
    }

    private fun runPosted() = posted.toList().also { posted.clear() }.forEach { it.second() }

    @Test fun postedWorkRunsOnceUnlessItIsTakenBack() {
        scope.post(5) { events += "a" }
        scope.post { events += "b" }.cancel()
        assertEquals(listOf(5L), posted.map { it.first })
        runPosted()
        assertEquals(listOf("a"), events)
    }

    @Test fun postedWorkMayBeOverBeforePostReturns() {
        isRunAtOnce = true
        scope.post { events += "a" }
        scope.post { error("b") }
        assertEquals(listOf("a"), events)
        assertEquals(listOf("a.x" to FailurePhase.EVENT_DELIVERY), failures)
        close()
        scope.post { events += "after" }
        assertEquals(listOf("a"), events)
    }

    @Test fun closingTakesBackWhatWaitsAndEndsTheListeners() {
        scope.post(5) { events += "late" }
        scope.ui.onActivity { _, _ -> events += "seen" }
        val task = posted.single().second
        close()
        assertTrue(posted.isEmpty() && listeners.isEmpty())
        // It may have been on its way to run.
        task()
        scope.post { events += "after" }
        runPosted()
        scope.ui.toast("x")
        assertEquals(emptyList<String>(), events + toasts)
    }

    @Test fun workThatFailsIsRecordedAndTheFeatureGoesOn() {
        scope.post { error("a") }
        scope.background { error("b") }
        scope.background { events += "c" }
        runPosted()
        work.forEach { it() }
        assertEquals(List(2) { "a.x" to FailurePhase.EVENT_DELIVERY }, failures)
        assertEquals(listOf("c"), events)
        assertTrue(!scope.isClosed && manager.state("a.x").installed)
    }

    @Test fun workInTheBackgroundIsDroppedOnceTheScopeClosed() {
        scope.background { events += "x" }
        close()
        work.forEach { it() }
        assertTrue(events.isEmpty())
    }

    @Test fun everyFeatureHasItsOwnFolder() = assertEquals(File("/features/a.x"), scope.folder)

    @Test fun aDialogNeedsAnActivity() {
        assertEquals(null, scope.ui.show<android.app.Dialog> { error("not reached") })
    }
}
