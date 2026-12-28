package io.github.nuke.oss.feature.common

import android.content.Context
import android.graphics.Typeface
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import io.github.nuke.oss.feature.api.FeatureScope
import io.github.nuke.oss.i18n.R
import io.github.nuke.oss.i18n.Strings

internal data class DetailRow(val label: String, val value: String)
internal data class DetailSection(val title: String, val rows: List<DetailRow>)

/** The rows with [query] in the label or the value; all of a section whose title has it. */
internal fun List<DetailSection>.search(query: String): List<DetailSection> {
    val wanted = query.trim()
    return mapNotNull { section ->
        if (section.title.contains(wanted, ignoreCase = true)) return@mapNotNull section
        section.rows.filter { it.label.contains(wanted, ignoreCase = true) || it.value.contains(wanted, ignoreCase = true) }.takeIf { it.isNotEmpty() }?.let { section.copy(rows = it) }
    }
}

internal fun List<DetailSection>.asText(): String = joinToString("\n\n") { section -> "[${section.title}]\n" + section.rows.joinToString("\n") { "${it.label}: ${it.value}" } }

/**
 * Main thread. Shows [sections] in a dialog with a search. A tap copies a value, a long press shows all of a long one; the
 * buttons copy or save everything, whatever the search shows. [note] stands at the end.
 */
internal fun FeatureScope.showDetails(title: Int, sections: List<DetailSection>, note: String?, onSave: (String) -> Unit) {
    ui.show { activity ->
        val builder = dialogFor(activity)
        val context = builder.context
        fun copy(text: String) = ui.toast(if (context.copyText(text)) R.string.notice_copied else R.string.notice_copy_failed)
        val rows = DetailRows(context, note)
        rows.sections = sections
        val list = ListView(context).apply {
            adapter = rows
            divider = null
            setOnItemClickListener { _, _, at, _ -> (rows.getItem(at) as? DetailRow)?.let { copy(it.value) } }
            setOnItemLongClickListener { _, _, at, _ -> rows.toggle(at) }
        }
        val search = EditText(context).apply {
            hint = Strings.get(R.string.notice_details_search)
            isSingleLine = true
            addTextChangedListener(
                object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(s: Editable) {
                        rows.sections = sections.search(s.toString())
                    }
                },
            )
        }
        val gap = context.dp(20f).toInt()
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(gap, 0, gap, 0)
            addView(search)
            addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        builder.setTitle(Strings.get(title)).setView(content)
            .setPositiveButton(Strings.get(R.string.notice_copy_all)) { _, _ -> copy(sections.asText()) }
            .setNeutralButton(Strings.get(R.string.notice_save)) { _, _ -> post { onSave(sections.asText()) } }
            .setNegativeButton(android.R.string.cancel, null).create()
    }
}

private class DetailRows(private val context: Context, private val note: String?) : BaseAdapter() {
    /** Titles and the note are texts, all else is a [DetailRow]. */
    private var items = emptyList<Any>()
    private val open = HashSet<Any>()
    var sections: List<DetailSection> = emptyList()
        set(value) {
            field = value
            items = if (value.isEmpty()) listOf(Strings.get(R.string.notice_details_none)) else value.flatMap { listOf(it.title) + it.rows } + listOfNotNull(note)
            notifyDataSetChanged()
        }

    fun toggle(at: Int): Boolean {
        val row = items[at] as? DetailRow ?: return false
        if (!open.remove(row)) open += row
        notifyDataSetChanged()
        return true
    }

    override fun getCount() = items.size
    override fun getItem(position: Int): Any = items[position]
    override fun getItemId(position: Int) = position.toLong()
    override fun isEnabled(position: Int) = items[position] is DetailRow

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView as? TextView ?: TextView(context).apply {
            setPadding(0, context.dp(8f).toInt(), 0, context.dp(8f).toInt())
            textSize = 15f
            ellipsize = TextUtils.TruncateAt.END
        }
        val item = items[position]
        view.typeface = if (item is DetailRow) Typeface.DEFAULT else Typeface.DEFAULT_BOLD
        view.maxLines = if (item is DetailRow && item !in open) CLOSED_LINES else Int.MAX_VALUE
        view.text = if (item is DetailRow) spanned(item, view) else item as String
        return view
    }

    private fun spanned(row: DetailRow, view: TextView) = SpannableStringBuilder(row.label).apply {
        setSpan(RelativeSizeSpan(0.8f), 0, length, 0)
        setSpan(ForegroundColorSpan(view.textColors.withAlpha(150).defaultColor), 0, length, 0)
        append("\n").append(row.value)
    }

    private companion object {
        /** One is the label. */
        const val CLOSED_LINES = 4
    }
}
