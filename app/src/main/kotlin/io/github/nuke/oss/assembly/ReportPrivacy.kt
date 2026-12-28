package io.github.nuke.oss.assembly

import io.github.nuke.oss.runtime.diagnostics.FailureRecord
import io.github.nuke.oss.runtime.diagnostics.OwnerType

/**
 * Makes failure records fit for a report that users share (docs/11 section 6): long numbers keep their first and last
 * two digits, file paths are left out, and exception messages, which may quote a chat, are kept only for the module's own system parts.
 */
internal object ReportPrivacy {
    private val NUMBER = Regex("\\d{5,}")
    private val PATH = Regex("""(?<![\w/])(/[\w.@~=+$-]+){2,}""")
    private val FRAME = Regex("""^\s*(at |\.\.\. \d+ )""")
    private val CAUSE = Regex("""^\s*(Caused by: |Suppressed: )[\w.$]+""")

    fun clean(record: FailureRecord): FailureRecord {
        val system = record.ownerType == OwnerType.SYSTEM
        val stack = if (system) record.stackTrace else withoutMessages(record)
        return record.copy(message = if (system) record.message?.let(::mask) else null, stackTrace = mask(stack))
    }

    private fun withoutMessages(record: FailureRecord): String =
        (listOf(record.errorClass) + record.stackTrace.lines().drop(1).mapNotNull { line ->
            if (FRAME.containsMatchIn(line)) line else CAUSE.find(line)?.value
        }).joinToString("\n")

    private fun mask(text: String): String = NUMBER.replace(PATH.replace(text, "<path>")) { m ->
        m.value.take(2) + "*".repeat(m.value.length - 4) + m.value.takeLast(2)
    }
}
