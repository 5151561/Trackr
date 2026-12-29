package com.trackr.ui.screens.me

import com.trackr.core.data.repository.AmapKeyDefaults
import com.trackr.core.testing.FakeAmapKeyRepository
import com.trackr.core.testing.FakeAppSigningInfo
import com.trackr.core.testing.MainDispatcherHolder
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AmapKeyViewModelTest {

    private val main = MainDispatcherHolder()
    private val androidKey = "a".repeat(32)
    private val webKey = "w".repeat(32)

    private lateinit var amapKeys: FakeAmapKeyRepository
    private lateinit var notices: MeNotices

    @BeforeTest
    fun setup() {
        main.install()
        amapKeys = FakeAmapKeyRepository()
        notices = MeNotices()
    }

    @AfterTest
    fun tearDown() {
        main.reset()
    }

    private fun createViewModel(
        defaults: AmapKeyDefaults = AmapKeyDefaults.NONE,
        signing: FakeAppSigningInfo = FakeAppSigningInfo()
    ) = AmapKeyViewModel(amapKeys = amapKeys, signingInfo = signing, defaults = defaults, notices = notices)

    @Test
    fun iosHasNoAndroidSlotOrSha1() {
        val state = createViewModel(
            defaults = AmapKeyDefaults(hasAndroidMapSdk = false),
            signing = FakeAppSigningInfo(appId = "com.trackr.ios", sha1 = null)
        ).uiState.value
        assertFalse(state.showAndroidSlot)
        assertNull(state.sha1)
    }

    @Test
    fun onlyWebKeyChanged_writesOnlyWebSlot() {
        val viewModel = createViewModel()

        viewModel.onEvent(AmapKeyEvent.EditWebKey("  $webKey \n"))
        assertEquals(webKey, viewModel.uiState.value.webInput)
        assertTrue(viewModel.uiState.value.canSave)

        viewModel.onEvent(AmapKeyEvent.Save)
        assertEquals(listOf<String?>(webKey), amapKeys.webKeyWrites)
        assertTrue(amapKeys.androidKeyWrites.isEmpty())
        assertTrue(amapKeys.hasMapKey.value)
        assertFalse(amapKeys.canShowMap.value)
        assertTrue(viewModel.uiState.value.closed)
        assertEquals("高德 Key 已保存：仅路线规划", notices.messages.value.single().text)
    }

    @Test
    fun clearingAndroidSlot_keepsWebSlot() {
        amapKeys = FakeAmapKeyRepository(androidKey = androidKey, webKey = webKey)
        val viewModel = createViewModel()
        assertEquals(androidKey, viewModel.uiState.value.androidInput)

        viewModel.onEvent(AmapKeyEvent.EditAndroidKey(""))
        viewModel.onEvent(AmapKeyEvent.Save)

        assertNull(amapKeys.androidKey.value)
        assertEquals(webKey, amapKeys.webKey.value)
        assertTrue(amapKeys.webKeyWrites.isEmpty())
    }

    @Test
    fun wrongLength_blocksSave_withHint() {
        val viewModel = createViewModel()
        viewModel.onEvent(AmapKeyEvent.EditAndroidKey("abc123"))

        val state = viewModel.uiState.value
        assertFalse(state.androidKeyValid)
        assertFalse(state.canSave)
        assertEquals("Key 需为 32 位字母或数字", state.androidHint)

        viewModel.onEvent(AmapKeyEvent.Save)
        assertTrue(amapKeys.androidKeyWrites.isEmpty())
        assertFalse(viewModel.uiState.value.closed)
    }
}
