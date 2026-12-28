package io.github.nuke.oss.feature.profile

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.feature.api.boolOption
import io.github.nuke.oss.feature.common.AddedViews
import io.github.nuke.oss.feature.common.copyText
import io.github.nuke.oss.feature.common.dp
import io.github.nuke.oss.feature.common.retry
import io.github.nuke.oss.feature.common.saveText
import io.github.nuke.oss.feature.common.tree
import io.github.nuke.oss.host.reflect.Members
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings
import io.github.nuke.oss.query.defs.AppQueries
import io.github.nuke.oss.query.defs.ProfileQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Optional
import io.github.nuke.oss.runtime.annotation.Requires
import java.io.IOException
import java.lang.ref.WeakReference
import java.lang.reflect.Modifier

/** Adds buttons to the head of somebody's page that copy what Douyin knows of them. */
@Feature(id = "profile.author_row", category = Category.PROFILE, hotToggle = true)
@Requires(queries = [ProfileQueries.NameHeader::class])
@Optional(queries = [AppQueries.GsonBuilder::class])
object AuthorRow : FeatureEntry {

    private const val INFO_AREA = "PandaHeaderInfoArea"

    /** Also buttons for everything that the page has got, as JSON. */
    val full = boolOption()

    private const val TAG = "nuke:author_row"
    private const val USER = "com.ss.android.ugc.aweme.profile.model.User"

    override fun FeatureScope.install() {
        val header = queries.method(ProfileQueries.NameHeader).declaringClass
        val bind = header.declaredMethods.filter { it.returnType == Void.TYPE && it.parameterTypes.singleOrNull()?.name == USER && !it.isSynthetic }
        check(bind.isNotEmpty()) { "Nothing in $header takes a user" }
        val added = AddedViews(this)
        after(*bind.toTypedArray()) {
            val user = args[0] ?: return@after
            val root = receiver?.let(::rootOf) ?: return@after
            retry(attempts = 50, delayMs = 100) {
                val block = root.tree().firstOrNull { it.javaClass.simpleName == "RoundedLinearLayout" }
                val place = (if (block != null) block.parent else root) as? LinearLayout ?: return@retry false
                place.findViewWithTag<View>(TAG)?.let(place::removeView)
                added.add(rowFor(user, place.context), place, 0)
                true
            }
        }
    }

    /** The place in the header with its texts, or else its first view. */
    private fun rootOf(header: Any): View? {
        val parts = objectsIn(header)
        // Its own class may be another one than the field says.
        val area = parts.firstOrNull { (type, part) -> type.simpleName == INFO_AREA || part.javaClass.simpleName == INFO_AREA }?.second
        val inArea = area?.let(::objectsIn).orEmpty().mapNotNull { it.second as? View }
        return inArea.firstOrNull { place -> inArea.any { it.parent === place } } ?: parts.firstNotNullOfOrNull { it.second as? View }
    }

    /** With the types of their fields. */
    private fun objectsIn(owner: Any): List<Pair<Class<*>, Any>> = generateSequence<Class<*>>(owner.javaClass) { it.superclass }.takeWhile { it != Any::class.java }
        .flatMap { it.declaredFields.asSequence() }.filter { !Modifier.isStatic(it.modifiers) && !it.type.isPrimitive }
        .mapNotNull { field -> field.apply { isAccessible = true }.get(owner)?.let { field.type to it } }.toList()

    private fun FeatureScope.rowFor(user: Any, context: Context): View = LinearLayout(context).apply {
        tag = TAG
        gravity = Gravity.CENTER_VERTICAL
        val gap = context.dp(8f).toInt()
        setPadding(gap, gap, gap, gap)
        // The page may be gone while its views are still there.
        val held = WeakReference(user)
        fun button(name: Int, act: (Any) -> Unit) = addView(
            TextView(context).apply {
                text = Strings.get(name)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(gap, gap / 2, gap, gap / 2)
                setOnClickListener { post { held.get()?.let(act) ?: ui.toast(R.string.notice_author_gone) } }
            },
        )
        fun copy(text: String) = ui.toast(if (context.copyText(text)) R.string.notice_copied else R.string.notice_copy_failed)
        button(R.string.notice_author_copy_uid) { copy(Members.fieldOrNull(it, "uid") as? String ?: "") }
        button(R.string.notice_author_copy_info) { copy(summary(it)) }
        if (config[full] && isAvailable(AppQueries.GsonBuilder)) {
            button(R.string.notice_author_copy_all) { user ->
                try {
                    copy(json(user))
                } catch (_: IOException) {
                    ui.toast(R.string.notice_copy_failed)
                }
            }
            button(R.string.notice_author_save_all) { save(it, context.applicationContext) }
        }
    }

    internal fun summary(user: Any): String {
        fun text(name: String) = Members.serializedOrNull(user, name) as? String ?: ""
        val picture = Members.serializedOrNull(user, "avatar_thumb")?.let { Members.serializedOrNull(it, "url_list") as? List<*> }?.firstOrNull() ?: ""
        return "UID: ${text("uid")}\nName: ${text("nickname")}\nSignature: ${text("signature")}\nAvatar: $picture"
    }

    /** Throws IOException whatever Douyin's library finds wrong. */
    private fun FeatureScope.json(user: Any): String = try {
        val builder = queries.clazz(AppQueries.GsonBuilder).getDeclaredConstructor().newInstance()
        val gson = checkNotNull(Members.call(Members.call(builder, "setPrettyPrinting")!!, "create"))
        gson.javaClass.getMethod("toJson", Any::class.java).invoke(gson, user) as String
    } catch (e: ReflectiveOperationException) {
        throw IOException((e.cause ?: e).toString(), e)
    }

    private fun FeatureScope.save(user: Any, context: Context) = background {
        val name = "author_${(Members.fieldOrNull(user, "uid") as? String).orEmpty().filter(Char::isLetterOrDigit)}_${System.currentTimeMillis()}.json"
        try {
            ui.toast(R.string.notice_saved_to, context.saveText(name, json(user)))
        } catch (e: IOException) {
            ui.toast(R.string.notice_save_failed, e.message ?: e.javaClass.simpleName)
        }
    }
}
