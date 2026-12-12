package com.nemuria.miya.ui.alarm

import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WheelCenterIndexTest {

    private fun item(index: Int, offset: Int, size: Int = 158) = object : LazyListItemInfo {
        override val index = index
        override val key: Any = index
        override val offset = offset
        override val size = size
    }

    /** 칸 158px(60dp, 2.625배), 앞뒤 여백도 한 칸. 레이아웃 정보는 앞 여백을 뺀 좌표라 시작이 음수다. */
    private fun layout(vararg items: LazyListItemInfo) = object : LazyListLayoutInfo {
        override val visibleItemsInfo = items.toList()
        override val viewportStartOffset = -158
        override val viewportEndOffset = 315
        override val totalItemsCount = 2
    }

    @Test
    fun `처음에는 첫 칸이 가운데다`() {
        assertEquals(0, wheelCenterIndex(layout(item(0, 0), item(1, 158))))
    }

    @Test
    fun `끝까지 넘겼는데 반올림으로 1픽셀 모자라도 마지막 칸을 고른다`() {
        // PM이 가운데 띠에 왔지만 첫 칸(AM)이 1픽셀 걸쳐 있어 firstVisibleItemIndex는 0이던 상황.
        assertEquals(1, wheelCenterIndex(layout(item(0, -157), item(1, 1))))
    }

    @Test
    fun `반 칸 넘게 끌면 다음 칸이다`() {
        assertEquals(1, wheelCenterIndex(layout(item(0, -90), item(1, 68))))
        assertEquals(0, wheelCenterIndex(layout(item(0, -60), item(1, 98))))
    }

    @Test
    fun `보이는 칸이 없으면 모른다`() {
        assertNull(wheelCenterIndex(layout()))
    }
}
