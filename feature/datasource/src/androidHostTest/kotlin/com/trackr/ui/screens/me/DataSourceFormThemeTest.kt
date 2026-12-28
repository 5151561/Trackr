package com.trackr.ui.screens.me

import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.ComponentSlot
import com.trackr.core.model.ComponentStyle
import com.trackr.core.model.UxProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w412dp-h1000dp")
class DataSourceFormThemeTest {
    @get:Rule val rule = createComposeRule()

    private val tiles = UxProfile.MaterialDefault.copy(components = mapOf(
        ComponentSlot.Hero to ComponentStyle.Bento,
        ComponentSlot.SettingsRows to ComponentStyle.Bento
    ))
    private val rows = UxProfile.NothingOs.copy(components = mapOf(
        ComponentSlot.Hero to ComponentStyle.Classic,
        ComponentSlot.SettingsRows to ComponentStyle.Classic
    ))

    @Test fun materialWithTiles() = checkSources(tiles, "ACTIVE · 使用中", "点圆点切换 · 点卡片看详情")
    @Test fun dashboardWithRows() = checkSources(rows, "使用中 · JSON 规则", "已添加 · 点圆点切换，点卡片看详情")

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h900dp")
    fun classicHeroKeepsActionsSeparateAtLargeFont() {
        val events = mutableListOf<DataSourceEvent>()
        val name = "示例公交数据源（市区及周边线路）"
        val host = "realtime.transit.example.org"
        val state = DataSourceUiState(
            active = ActiveSourceUi(true, name, host),
            rules = listOf(SavedRuleUi("a", name, host, active = true, token = ""))
        )
        rule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(1.5f)) {
                TrackrTheme(uxProfile = UxProfile.MaterialDefault) { DataSourceScreen(state, events::add) }
            }
        }
        rule.onNodeWithText(name, useUnmergedTree = true).assertIsDisplayed()
        val address = rule.onNodeWithText(host, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val stop = rule.onNodeWithTag("btn_disconnect_source").assertIsDisplayed().getUnclippedBoundsInRoot()
        val detail = rule.onNodeWithText("查看详情").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(address.bottom <= stop.top && address.bottom <= detail.top)
        assertTrue(stop.right < detail.left || stop.bottom <= detail.top)
        rule.onNodeWithText("查看详情").performClick()
        assertEquals(listOf(DataSourceEvent.OpenRuleDetail("a")), events)
    }

    private fun checkSources(profile: UxProfile, active: String, header: String) {
        val events = mutableListOf<DataSourceEvent>()
        val state = DataSourceUiState(
            active = ActiveSourceUi(true, "示例", "example.org"),
            rules = listOf(SavedRuleUi("a", "示例", "example.org", active = true, token = "")),
            protocolConfigured = true, protocolHost = "example.com"
        )
        rule.setContent { TrackrTheme(uxProfile = profile) { DataSourceScreen(state, events::add) } }
        rule.onNodeWithTag("saved_rule_a").assertIsSelected().performClick()
        rule.onNodeWithText(active, useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText(header).assertIsDisplayed()
        rule.onNodeWithTag("switch_protocol").performClick()
        rule.onNodeWithTag("btn_add_rule").performClick()
        assertEquals(listOf(DataSourceEvent.OpenRuleDetail("a"), DataSourceEvent.UseProtocol, DataSourceEvent.AddRule), events)
    }
}
