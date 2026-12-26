package io.github.nuke.oss.feature.common

import io.github.nuke.oss.feature.common.ScreenNode.Kind
import io.github.nuke.oss.feature.common.ScreenRules.Clean
import io.github.nuke.oss.feature.common.ScreenRules.Control
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenRulesTest {
    private fun node(type: String, kind: Kind = Kind.OTHER, vararg children: ScreenNode, text: String? = null, hint: String? = null, id: String? = null) =
        ScreenNode(type, kind, text, hint, id, children.toList())

    private fun text(text: String?) = node("android.widget.TextView", Kind.TEXT, text = text)
    private fun box(vararg children: ScreenNode) = node("X.Box", Kind.LINEAR, *children)
    private fun screen(vararg children: ScreenNode) = node("DecorView", Kind.FRAME, *children)
    private fun names(nodes: List<ScreenNode>) = nodes.map { it.name }

    private val everything = Clean(keepProgress = false, hideDanmaku = true, keepInfo = false)

    @Test fun theCleanScreenLosesWhatLiesOverTheVideo() {
        val screen = screen(
            node("a.MainBottomTabContainer"), node("a.MainTitleBar", Kind.FRAME, node("a.MainTabStripNew")), node("a.MusicCoverContainerLayout"),
            node("a.DanmakuView"), node("a.ProSeekBarView"), node("a.Bar", Kind.SEEK_BAR), node("a.AwemeIntroInfoLayout"), node("a.HashTagInteractStickerViewNew"),
            node("com.ss.android.ugc.aweme.feed.ui.FeedRightScaleView", Kind.LINEAR), node("a.EnterBottomLayout", Kind.RELATIVE), node("a.VideoView"),
        )
        val all = ScreenRules.clean(screen, everything)
        assertEquals(listOf("DanmakuView", "ProSeekBarView", "Bar", "AwemeIntroInfoLayout", "HashTagInteractStickerViewNew", "FeedRightScaleView"), names(all.covers))
        assertEquals(listOf("MainBottomTabContainer", "MainTitleBar", "MainTabStripNew", "MusicCoverContainerLayout"), names(all.bars))
        val less = ScreenRules.clean(screen, Clean(keepProgress = true, hideDanmaku = false, keepInfo = true))
        assertEquals(listOf("HashTagInteractStickerViewNew", "FeedRightScaleView"), names(less.covers))
    }

    @Test fun entriesAreKnownByTheirTexts() {
        val feedback = box(text("反馈"))
        val full = box(text("全屏观看"), text("x"))
        val music = node("a.Row", Kind.RELATIVE)
        val screen = screen(feedback, box(text("反馈一下")), full, node("a.FpsControlFrameLayout", Kind.FRAME, box(music)))
        val plan = ScreenRules.clean(screen, everything)
        assertEquals(listOf(feedback, full), plan.covers)
        assertEquals(listOf(music), plan.bars)
    }

    @Test fun searchBarsAndMessageEntries() {
        fun layout(vararg parts: ScreenNode) = node("androidx.constraintlayout.widget.ConstraintLayout", Kind.OTHER, *parts)
        fun field(hint: String?) = node("a.Field", Kind.EDIT_TEXT, hint = hint)
        fun row(vararg parts: ScreenNode) = node("a.QLayout", Kind.RELATIVE, *parts)
        fun isCover(part: ScreenNode) = part in ScreenRules.clean(screen(part), everything).covers
        assertEquals(
            listOf(true, true, true, false, false, false, false),
            listOf(
                layout(field("猜你想搜")), layout(text("x"), box(text("搜索"))), layout(text("转发到日常")), layout(field("abc"), text("x")),
                layout(field(null), text("搜索")), layout(text(null), text("搜索")), layout(),
            ).map(::isCover),
        )
        assertEquals(listOf(true, false, false), listOf(row(text("x"), text("发私信")), row(text(null), text("私信")), row(text("x"))).map(::isCover))
    }

    @Test fun nothingOfTheCommentsIsTouched() {
        val inside = node("a.AwemeIntroInfoLayout")
        val beside = node("a.AwemeIntroInfoLayout")
        val sheet = node("a.MeasureOnceFrameLayout", Kind.FRAME, node("com.ss.android.ugc.aweme.comment.MeasureOnceFrameLayout", Kind.FRAME, inside), beside)
        val screen = screen(sheet, node("a.MainTitleBar"))
        assertEquals(listOf(beside), ScreenRules.clean(screen, everything).covers)
        val regions = ScreenRules.regions(screen)
        assertEquals(listOf(listOf(beside), 1, 0), listOf(regions.bottom, regions.top.size, regions.right.size))
    }

    @Test fun everyRegionHasItsControls() {
        val music = node("a.FpsControlFrameLayout", Kind.FRAME, box(text("听抖音")))
        val style = node("a.FpsControlFrameLayout", Kind.FRAME, text("拍同款"))
        val full = box(text("全屏观看"))
        val regions = ScreenRules.regions(
            screen(
                node("a.MainBottomTabContainer"), node("a.Bar", Kind.SEEK_BAR), full, node("a.MainTitleBar"), node("a.FeedRightScaleView"), music, style,
                node("a.FpsControlFrameLayout", Kind.FRAME, text("x")),
            ),
        )
        assertEquals(listOf("MainBottomTabContainer", "Bar", "Box"), names(regions.bottom))
        assertEquals(listOf("MainTitleBar"), names(regions.top))
        assertEquals(listOf("FeedRightScaleView", "FpsControlFrameLayout", "FpsControlFrameLayout"), names(regions.right))
        assertTrue(music in regions.right && style in regions.right && full in regions.bottom)
    }

    @Test fun singleControls() {
        val icons = List(3) { node("a.AntiBurnSmartImageView") }
        val feedback = box(text("反馈"))
        val danmaku = node("a.DanmakuVisibilityFrameLayout")
        val screen = screen(node("a.MainTitleBar", Kind.FRAME, icons[0], box(icons[1], icons[2])), feedback, danmaku, node("a.AntiBurnSmartImageView"))
        fun found(vararg wanted: Control) = ScreenRules.controls(screen, wanted.toSet())
        assertEquals(listOf(icons[0]), found(Control.SEARCH))
        assertEquals(icons.drop(1), found(Control.MENU))
        assertEquals(listOf(feedback, danmaku), found(Control.FEEDBACK, Control.DANMAKU, Control.FULL_SCREEN))
        assertEquals(emptyList<ScreenNode>(), found())
    }

    @Test fun buttonsForCommentsAndSharing() {
        val comment = node("a.HPFrameLayout", id = "comment_layout")
        val share = node("a.FrameLayoutHoldTouchListener", id = "comment_layout")
        val screen = screen(node("a.HPFrameLayout", id = "x"), box(comment, share))
        assertEquals(listOf(listOf(comment), listOf(share)), listOf(ScreenRules.commentButtons(screen), ScreenRules.shareButtons(screen)))
    }
}
