package io.github.nuke.oss.ui

import android.content.ContextWrapper
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.bytedance.ies.dmt.ui.common.views.CommonItemView
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

private val context = ContextWrapper(null)

/** The views of android.jar remember nothing, so these keep what the row looks at. */
class SettingsRowTest {
    private class Box(vararg val views: View) : FrameLayout(context) {
        override fun getChildCount() = views.size
        override fun getChildAt(index: Int) = views[index]
    }

    private class SettingNestedScrollView(val child: Column) : FrameLayout(context) {
        override fun getChildCount() = 1
        override fun getChildAt(index: Int) = child
    }

    private class Column(vararg val views: View, val direction: Int = VERTICAL) : LinearLayout(context) {
        override fun getOrientation() = direction
        override fun getChildCount() = views.size
        override fun getChildAt(index: Int) = views[index]
    }

    private val row = SettingsRow(javaClass.classLoader!!)
    private fun item() = CommonItemView(context)

    @Test fun theListInTheScrollViewEvenWhenItsRowsAreInGroups() {
        val list = Column(Column(item()), Column(item(), item(), item()))
        val other = Column(item(), item(), item(), item(), item())
        assertSame(list, row.findList(Box(other, SettingNestedScrollView(list))))
    }

    @Test fun ofSeveralScrollViewsTheOneWithRows() {
        val list = Column(item())
        assertSame(list, row.findList(Box(SettingNestedScrollView(Column(View(context))), SettingNestedScrollView(list))))
    }

    @Test fun withoutAScrollViewTheListWithMostRows() {
        val list = Column(item(), item())
        assertSame(list, row.findList(Box(Column(item()), Box(list), Column(item(), item(), item(), direction = LinearLayout.HORIZONTAL))))
    }

    @Test fun aPageWithoutRowsHasNoList() {
        assertNull(row.findList(Box(SettingNestedScrollView(Column(View(context))), Column())))
    }

    @Test fun anotherDouyinHasNoRowType() {
        assertThrows(ClassNotFoundException::class.java) { SettingsRow(ClassLoader.getSystemClassLoader().parent) }
    }
}
