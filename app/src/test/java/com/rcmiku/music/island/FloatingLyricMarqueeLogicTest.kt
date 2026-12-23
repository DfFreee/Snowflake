package com.rcmiku.music.island

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingLyricMarqueeLogicTest {

    @Test
    fun resetsMarqueeOnlyWhenLyricTextActuallyChanges() {
        assertFalse(FloatingLyricMarqueePolicy.shouldResetMarquee("同一句歌词", "同一句歌词"))
        assertTrue(FloatingLyricMarqueePolicy.shouldResetMarquee("第一句歌词", "第二句超长需要平滑滚动的歌词"))
        assertTrue(FloatingLyricMarqueePolicy.shouldResetMarquee("♪", "开始唱歌啦"))
    }
}
