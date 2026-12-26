package io.github.nuke.oss.feature.danmaku

import io.github.nuke.oss.feature.api.FeatureEntry
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.feature.api.after
import io.github.nuke.oss.query.defs.DanmakuQueries
import io.github.nuke.oss.runtime.annotation.Category
import io.github.nuke.oss.runtime.annotation.Feature
import io.github.nuke.oss.runtime.annotation.Requires
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.concurrent.atomic.AtomicReference
import kotlin.random.Random

/** Gives each danmaku a light colour by chance; every fourth stays white. */
@Feature(id = "danmaku.colorful", category = Category.DANMAKU, hotToggle = true)
@Requires(queries = [DanmakuQueries.Style::class])
object Colorful : FeatureEntry {

    private const val WHITE = -1
    private val COLOR = Regex("textColor=(-?\\d+)")

    override fun FeatureScope.install() {
        val style = queries.clazz(DanmakuQueries.Style)
        val int = Int::class.javaPrimitiveType
        val constructors = style.declaredConstructors.filter { !it.isSynthetic && it.parameterTypes.getOrNull(1) == int }
        val numbers = style.declaredFields.filter { it.type == int && !Modifier.isStatic(it.modifiers) }.onEach { it.isAccessible = true }
        check(constructors.isNotEmpty() && numbers.isNotEmpty()) { "${style.name} has no colour" }
        val color = AtomicReference<Field?>()
        after(*constructors.toTypedArray()) {
            val made = receiver?.takeIf { it.javaClass == style } ?: return@after
            val field = color.get() ?: checkNotNull(findColor(made, numbers)) { "None of the numbers of ${style.name} is the colour" }.also(color::set)
            field.setInt(made, lightColor(Random))
        }
    }

    /** The names of the fields say nothing, but [style] prints its colour: this is the one that changes what it prints. */
    internal fun findColor(style: Any, numbers: List<Field>): Field? = numbers.singleOrNull { field ->
        val own = field.getInt(style)
        val other = own xor 0x5A5A5A5A
        field.setInt(style, other)
        val printed = COLOR.find(style.toString())?.groupValues?.get(1)
        field.setInt(style, own)
        printed == other.toString()
    }

    /** Light enough to be read on a video. */
    internal fun lightColor(random: Random): Int {
        if (random.nextInt(4) == 0) return WHITE
        while (true) {
            val rgb = random.nextInt(1 shl 24)
            if ((rgb shr 16) * 0.299 + (rgb shr 8 and 0xFF) * 0.587 + (rgb and 0xFF) * 0.114 >= 150) return 0xFF000000.toInt() or rgb
        }
    }
}
