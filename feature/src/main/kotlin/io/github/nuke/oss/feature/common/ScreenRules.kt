package io.github.nuke.oss.feature.common

import io.github.nuke.oss.feature.common.ScreenNode.Kind

/**
 * Which views over a video are what. Douyin's ids change with each version, so a view is known by its class, its text and
 * its place. The comments are built from the same general classes; nothing that is in them or holds them ever counts.
 */
internal object ScreenRules {
    private const val COMMENTS = "com.ss.android.ugc.aweme.comment."

    // The host's own texts.
    private const val FEEDBACK = "反馈" // i18n-ignore
    private const val FULL_SCREEN = "全屏观看" // i18n-ignore
    private const val SEARCH = "搜索" // i18n-ignore
    private const val FORWARD = "转发到日常" // i18n-ignore
    private const val MESSAGE = "私信" // i18n-ignore
    private const val SAME_STYLE = "同款" // i18n-ignore
    private const val LISTEN = "听抖音" // i18n-ignore

    private val HOLDERS = setOf(
        "FeedRightScaleView", "MainTitleBarContainer", "MeasureOnceFrameLayout", "AdHalfWebPageContainer", "ConsumeCommentStickerOldView",
        "MeasureOnceRelativeLayout2", "MeasureOnceRelativeLayout", "InterceptTouchRelativeLayout", "EnterBottomLayout",
    )

    class Clean(val keepProgress: Boolean, val hideDanmaku: Boolean, val keepInfo: Boolean)

    /** What an empty screen lacks: [covers] could stay in their place unseen, [bars] take room themselves. */
    class CleanPlan(val covers: List<ScreenNode>, val bars: List<ScreenNode>)

    fun clean(root: ScreenNode, options: Clean): CleanPlan {
        val covers = LinkedHashSet<ScreenNode>()
        val bars = LinkedHashSet<ScreenNode>()
        for (node in root.below) {
            when {
                node.name == "MusicCoverContainerLayout" -> bars += node
                node.name == "FpsControlFrameLayout" -> bars += node.below.filter { it.kind == Kind.RELATIVE }
                node.name == "DanmakuView" || node.name == "DDanmakuComposeView" -> if (options.hideDanmaku) covers += node
                node.kind == Kind.SEEK_BAR || node.name == "ProSeekBarView" || node.name == "CustomizedUISeekBar" -> if (!options.keepProgress) covers += node
                node.isEntry(FEEDBACK) || node.isEntry(FULL_SCREEN) -> covers += listOfNotNull(node.parent)
                node.name == "MainBottomTabContainer" || node.name == "MainTitleBar" || node.name == "MainTabStripNew" -> bars += node
                node.name == "AwemeIntroInfoLayout" || node.name == "MeasureOnceCheckDrawChildFrameLayout" -> if (!options.keepInfo) covers += node
                node.name == "HashTagInteractStickerViewNew" -> covers += node
                node.type == "androidx.constraintlayout.widget.ConstraintLayout" -> if (isSearchBar(node)) covers += node
                node.name == "QLayout" && node.kind == Kind.RELATIVE -> if (hasMessageEntry(node)) covers += node
                node.name in HOLDERS && (node.kind == Kind.LINEAR || node.kind == Kind.FRAME) -> covers += node
            }
        }
        val comments = commentsIn(root)
        return CleanPlan(covers.filter { it !in comments }, bars.filter { it !in comments })
    }

    class Regions(val bottom: List<ScreenNode>, val top: List<ScreenNode>, val right: List<ScreenNode>)

    fun regions(root: ScreenNode): Regions {
        val bottom = LinkedHashSet<ScreenNode>()
        val top = LinkedHashSet<ScreenNode>()
        val right = LinkedHashSet<ScreenNode>()
        for (node in root.below) {
            when (node.name) {
                "MainBottomTabContainer", "AdHalfWebPageContainer", "AwemeIntroInfoLayout", "MeasureOnceFrameLayout" -> bottom += node
                "MainTitleBar", "MainTabStripNew" -> top += node
                "FeedRightScaleView", "MusicCoverContainerLayout", "MeasureOnceRelativeLayout2" -> right += node
                "FpsControlFrameLayout" -> if (node.below.any { it.kind == Kind.TEXT && (it.text == LISTEN || SAME_STYLE in it.text.orEmpty()) }) right += node
            }
            if (node.kind == Kind.SEEK_BAR) bottom += node
            if (node.isEntry(FULL_SCREEN)) bottom += listOfNotNull(node.parent)
        }
        val comments = commentsIn(root)
        return Regions(bottom.filter { it !in comments }, top.filter { it !in comments }, right.filter { it !in comments })
    }

    enum class Control { FEEDBACK, SEARCH, MENU, DANMAKU, FULL_SCREEN }

    fun controls(root: ScreenNode, wanted: Set<Control>): List<ScreenNode> {
        val found = LinkedHashSet<ScreenNode>()
        for (node in root.below) {
            if (node.isEntry(FEEDBACK) && Control.FEEDBACK in wanted || node.isEntry(FULL_SCREEN) && Control.FULL_SCREEN in wanted) {
                found += listOfNotNull(node.parent)
            }
            if (node.name == "DanmakuVisibilityFrameLayout" && Control.DANMAKU in wanted) found += node
            if (node.name == "MainTitleBar") {
                // Only their order tells the icons apart.
                val icons = node.below.filter { it.name == "AntiBurnSmartImageView" }.toList()
                if (Control.SEARCH in wanted) found += icons.take(1)
                if (Control.MENU in wanted) found += icons.drop(1)
            }
        }
        return found.toList()
    }

    fun commentButtons(root: ScreenNode): List<ScreenNode> = root.below.filter { it.id == "comment_layout" && it.name == "HPFrameLayout" }.toList()

    fun shareButtons(root: ScreenNode): List<ScreenNode> = root.below.filter { it.name == "FrameLayoutHoldTouchListener" }.toList()

    /** The text of an entry; the entry is its parent. */
    private fun ScreenNode.isEntry(label: String): Boolean = kind == Kind.TEXT && text == label

    /** By the first texts in it. One that is not filled in yet leaves it open what this is. */
    private fun isSearchBar(node: ScreenNode): Boolean {
        for (part in node.below) {
            when (part.kind) {
                Kind.EDIT_TEXT -> if ((part.hint ?: return false).length > 3) return true
                Kind.TEXT -> if ((part.text ?: return false).let { it == SEARCH || it == FORWARD }) return true
                else -> Unit
            }
        }
        return false
    }

    private fun hasMessageEntry(node: ScreenNode): Boolean =
        node.below.filter { it.kind == Kind.TEXT || it.kind == Kind.EDIT_TEXT }.map { it.text }.takeWhile { it != null }.any { MESSAGE in it!! }

    private fun commentsIn(root: ScreenNode): Set<ScreenNode> {
        val found = HashSet<ScreenNode>()
        for (node in root.below) {
            if (!node.type.startsWith(COMMENTS)) continue
            found += node
            found += node.below
            found += generateSequence(node.parent) { it.parent }
        }
        return found
    }
}
