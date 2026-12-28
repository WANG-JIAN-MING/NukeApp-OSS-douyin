package io.github.nuke.oss.feature.other

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.before
import io.github.nuke.oss.query.defs.PermissionQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.reflect.Method

/** Douyin does not ask for the permission to show notifications. Each of its ways to ask ends as if the user had closed it. */
@Feature(id = "other.block_notification_prompts", category = Category.OTHER, hotToggle = true)
@Requires(queries = [PermissionQueries.LoadGuide::class, PermissionQueries.GuideFailed::class, PermissionQueries.NoGuide::class, PermissionQueries.ShowAlert::class])
object BlockNotificationPrompts : FeatureEntry {

    override fun FeatureScope.install() {
        val guideFailed = queries.method(PermissionQueries.GuideFailed).apply { isAccessible = true }
        val noGuide = queries.field(PermissionQueries.NoGuide)
        before(PermissionQueries.LoadGuide) {
            val listener = args[2]
            returnEarly(null)
            if (listener != null) post { guideFailed.invoke(listener, noGuide.get(null)) }
        }

        val alert = queries.method(PermissionQueries.ShowAlert)
        val (at, alertFailed) = failureIn(alert.parameterTypes)
        before(alert) {
            val callback = args[at]
            returnEarly(null)
            if (callback != null) post { alertFailed.invoke(callback, "The prompt is blocked", false) }
        }

        // All ways to ask Android end here. The answer comes later, as that of the user would.
        before(Activity::class.java.getMethod("requestPermissions", Array<String>::class.java, Int::class.javaPrimitiveType)) {
            val activity = receiver as Activity
            val wanted = args[0] as? Array<*> ?: return@before
            val code = args[1] as Int
            if (!isForNotifications(wanted) || activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return@before
            returnEarly(null)
            post {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    activity.onRequestPermissionsResult(code, arrayOf(Manifest.permission.POST_NOTIFICATIONS), intArrayOf(PackageManager.PERMISSION_DENIED))
                }
            }
        }
    }

    /** Whoever asks for more at the same time gets the dialog. */
    internal fun isForNotifications(wanted: Array<*>): Boolean = wanted.singleOrNull() == Manifest.permission.POST_NOTIFICATIONS

    /** The parameter that is told of a failure, and by which method. Its place changed between versions of Douyin. */
    internal fun failureIn(parameters: Array<Class<*>>): Pair<Int, Method> = parameters.withIndex().mapNotNull { (index, type) ->
        if (type.name.startsWith("android.") || type.name.startsWith("java.")) return@mapNotNull null
        type.methods.singleOrNull {
            it.returnType == Void.TYPE && it.parameterTypes.contentEquals(arrayOf(String::class.java, Boolean::class.javaPrimitiveType))
        }?.let { index to it.apply { isAccessible = true } }
    }.let { checkNotNull(it.singleOrNull()) { "${it.size} parameters can be told of a failure" } }
}
