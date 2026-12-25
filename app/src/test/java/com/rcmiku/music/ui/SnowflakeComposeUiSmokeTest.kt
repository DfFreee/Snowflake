package com.rcmiku.music.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.rcmiku.music.appearance.UiStyleMode
import com.rcmiku.music.data.LastPlayedTrackRecord
import com.rcmiku.music.ui.components.ReleaseNotesDialog
import com.rcmiku.music.ui.components.ResumeLastPlayedBanner
import com.rcmiku.music.ui.components.UrlEditDialog
import com.rcmiku.music.ui.designsystem.SnowflakeActionButton
import com.rcmiku.music.ui.glass.LocalUiStyleMode
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.update.ReleaseNoteEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * JVM Robolectric + Compose UI smoke tests (runs headlessly on CI without an emulator).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SnowflakeComposeUiSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dualUiModes_renderGlassSurfaceAndActionButtonWithoutCrash() {
        var clicked = 0
        composeRule.setContent {
            MaterialTheme {
                Column {
                    CompositionLocalProvider(LocalUiStyleMode provides UiStyleMode.MATERIAL_3) {
                        SnowflakeGlassSurface {
                            SnowflakeActionButton(onClick = { clicked++ }) {
                                Text("纯净 M3 按钮")
                            }
                        }
                    }
                    CompositionLocalProvider(LocalUiStyleMode provides UiStyleMode.LIQUID_GLASS) {
                        SnowflakeGlassSurface {
                            Text("液态玻璃卡片")
                        }
                    }
                }
            }
        }
        composeRule.onNodeWithText("纯净 M3 按钮").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("液态玻璃卡片").assertIsDisplayed()
        assertEquals(1, clicked)
    }

    @Test
    fun urlEditDialog_blocksInsecureHttpAndAcceptsHttps() {
        var confirmed: String? = null
        var dismissed = 0
        composeRule.setContent {
            MaterialTheme {
                UrlEditDialog(
                    title = "自定义解灰接口（高级）",
                    currentUrl = "",
                    defaultUrl = "",
                    placeholder = "https://example.com",
                    requireHttps = true,
                    onDismiss = { dismissed++ },
                    onConfirm = { confirmed = it }
                )
            }
        }
        composeRule.onNodeWithText("服务器地址").performTextInput("http://insecure.example")
        composeRule.onNodeWithText("确定").performClick()
        composeRule.onNodeWithText("出于安全考虑，请使用 https:// 开头的加密地址").assertIsDisplayed()
        assertNull(confirmed)
        assertEquals(0, dismissed)

        composeRule.onNodeWithText("服务器地址").performTextClearance()
        composeRule.onNodeWithText("服务器地址").performTextInput("https://safe.example")
        composeRule.onNodeWithText("确定").performClick()
        assertEquals("https://safe.example", confirmed)
        assertEquals(1, dismissed)
    }

    @Test
    fun resumeLastPlayedBanner_triggersResumeAndDismissCallbacks() {
        var resumed = false
        var dismissed = false
        val record = LastPlayedTrackRecord(
            sourceKey = "local",
            mediaId = "local:1",
            title = "雪花序曲",
            artist = "Snowflake",
            updatedAtMs = 1_700_000_000_000L
        )
        composeRule.setContent {
            MaterialTheme {
                ResumeLastPlayedBanner(
                    visible = true,
                    record = record,
                    onResumeClick = { resumed = true },
                    onDismissClick = { dismissed = true }
                )
            }
        }
        composeRule.onNodeWithText("继续播放：雪花序曲 - Snowflake").assertIsDisplayed().performClick()
        assertTrue(resumed)

        composeRule.onNodeWithContentDescription("忽略继续播放提示").assertIsDisplayed().performClick()
        assertTrue(dismissed)
    }

    @Test
    fun releaseNotesDialog_rendersHighlightsAndHandlesDismiss() {
        var closed = false
        val entry = ReleaseNoteEntry(
            versionCode = 26,
            versionName = "1.5.3",
            title = "Snowflake v1.5.3 更新内容",
            highlights = listOf(
                "进程内 MP4 极速无损提取音轨",
                "关闭全局明文流量与更新双强校验"
            )
        )
        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyleMode provides UiStyleMode.MATERIAL_3) {
                    ReleaseNotesDialog(entry = entry, onDismiss = { closed = true })
                }
            }
        }
        composeRule.onNodeWithText("Snowflake v1.5.3 更新内容").assertIsDisplayed()
        composeRule.onNodeWithText("进程内 MP4 极速无损提取音轨").assertIsDisplayed()
        composeRule.onNodeWithText("关闭全局明文流量与更新双强校验").assertIsDisplayed()
        composeRule.onNodeWithText("知道了").performClick()
        assertTrue(closed)
    }
}
