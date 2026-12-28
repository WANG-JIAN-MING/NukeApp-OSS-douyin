package io.github.nuke.oss.feature.common

import android.app.Activity
import android.app.Dialog
import android.content.Context
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.host.dex.HostSubclass
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.defs.ShareQueries
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Modifier

/**
 * Adds an action in front of those in the share panel of each video. The panel closes, and [onClick] gets the Activity and the
 * video on the main thread. Needs the queries in [ShareQueries] from ShowPanel to ShareTool.
 */
internal fun FeatureScope.addShareAction(title: Int, icon: Int, isWanted: () -> Boolean = { true }, onClick: (activity: Activity, video: Any) -> Unit) {
    val show = queries.method(ShareQueries.ShowPanel)
    val start = queries.method(ShareQueries.StartAction)
    val label = queries.method(ShareQueries.ActionLabel).name
    val tap = queries.method(ShareQueries.TapAction).name
    val tool = checkNotNull(queries.method(ShareQueries.ShareTool).apply { isAccessible = true }.invoke(null)) { "Douyin has no share tool" }

    // An action holds a context of its own with what the panel was opened for.
    val base = start.declaringClass
    val arguments = start.parameterTypes.single()
    val shared = queries.clazz(ShareQueries.SharedThing)
    val argumentsOf = show.declaringClass.only(arguments)
    val sharedOf = arguments.only(shared)
    val contextOf = base.declaredFields.single { field -> field.type.declaredFields.any { it.type == shared } }.apply { isAccessible = true }
    val context = contextOf.type

    val getters = base.declaredMethods.filter { Modifier.isAbstract(it.modifiers) && it.name != tap }
    check(getters.count { it.name == label } == 1 && getters.all { it.parameterCount == 0 && it.returnType in setOf(String::class.java, Int::class.javaObjectType) }) {
        "$base is not what it was"
    }
    val made = HostSubclass(base, emptyList(), getters + base.getDeclaredMethod(tap))

    before(ShareQueries.ShowPanel) {
        val panel = receiver as? Dialog ?: return@before
        val rows = args[0] as? List<*> ?: return@before
        val first = rows.firstOrNull() as? List<*> ?: return@before
        if (!isWanted() || first.any { !base.isInstance(it) }) return@before
        val argument = argumentsOf.get(panel) ?: return@before
        val thing = sharedOf.get(argument) ?: return@before
        // Pages of users and others are shared in the same panel.
        if (Members.callOrNull(tool, "extractAwemeFromSharePackage", thing) == null) return@before
        val activity = panel.ownerActivity ?: panel.context.activity() ?: return@before
        val held = WeakReference(thing)
        val name = Strings.get(title)
        val action = made.newInstance(
            InvocationHandler { _, method, _ ->
                when {
                    method.name == tap -> true.also {
                        post {
                            // Douyin may use the panel again for another video.
                            val current = argumentsOf.get(panel)?.let(sharedOf::get)?.takeIf { it === held.get() }
                            panel.dismiss()
                            val video = current?.let { Members.callOrNull(tool, "extractAwemeFromSharePackage", it) }
                            if (video != null && !activity.isFinishing && !activity.isDestroyed) onClick(activity, video)
                        }
                    }
                    method.name == label -> name
                    method.returnType == String::class.java -> "nuke_$title"
                    else -> icon
                }
            },
        )
        val own = checkNotNull(contextOf.get(action)) { "$base has no context" }
        for ((type, value) in listOf(shared to thing, arguments to argument, Dialog::class.java to panel, Context::class.java to activity)) context.only(type).set(own, value)
        // Copies, since the lists may be shared or fixed.
        args[0] = listOf(listOf(action) + first) + rows.drop(1)
    }
}

/** What [addShareAction] needs. */
internal val SHARE_ACTION = listOf(
    ShareQueries.ShowPanel, ShareQueries.StartAction, ShareQueries.ActionLabel, ShareQueries.TapAction, ShareQueries.ShareTool, ShareQueries.SharedThing,
)

/** The first field of an object that has [type]. */
internal fun Class<*>.only(type: Class<*>): Field =
    declaredFields.first { it.type == type && !Modifier.isStatic(it.modifiers) }.apply { isAccessible = true }
