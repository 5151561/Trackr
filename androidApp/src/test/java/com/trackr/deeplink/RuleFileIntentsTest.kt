package com.trackr.deeplink

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.trackr.core.data.repository.PendingRuleImport
import com.trackr.core.network.provider.rule.RuleValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class RuleFileIntentsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun extractUri_acceptsViewAndSendWithContentOrFile() {
        val contentUri = Uri.parse("content://com.example.files/download/bus.json")
        val viewIntent = Intent(Intent.ACTION_VIEW, contentUri)
        assertEquals(contentUri, RuleFileIntents.extractUri(viewIntent))

        val fileUri = Uri.parse("file:///sdcard/Download/bus.json")
        val sendIntent = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, fileUri)
        assertEquals(fileUri, RuleFileIntents.extractUri(sendIntent))
    }

    @Test
    fun extractUri_ignoresUnsupportedSchemesAndActions() {
        listOf(
            null,
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/rule.json")),
            Intent(Intent.ACTION_VIEW, Uri.parse("trackr://line/034/L1")),
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, Uri.parse("https://example.com/rule.json")),
            // 坏类型 extra：不崩溃，返回 null
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, "not-a-uri")
        ).forEach { intent ->
            assertNull(RuleFileIntents.extractUri(intent))
        }
    }

    @Test
    fun consume_clearsViewDataAndSendStream() {
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse("content://com.example.files/bus.json"))
        RuleFileIntents.consume(viewIntent)
        assertNull(viewIntent.data)
        assertNull(RuleFileIntents.extractUri(viewIntent))

        val sendIntent = Intent(Intent.ACTION_SEND)
            .putExtra(Intent.EXTRA_STREAM, Uri.parse("content://com.example.files/bus.json"))
        RuleFileIntents.consume(sendIntent)
        assertNull(sendIntent.action)
        assertNull(RuleFileIntents.extractUri(sendIntent))
    }

    @Test
    fun readJson_readsExternalFileSuccessfully() {
        val tempFile = File.createTempFile("trackr-rule-", ".json")
        try {
            val content = """{"schemaVersion":1,"name":"测试规则"}"""
            tempFile.writeText(content)
            val result = RuleFileIntents.readJson(context, Uri.fromFile(tempFile))
            assertTrue(result is PendingRuleImport.Content)
            result as PendingRuleImport.Content
            assertEquals(content, result.text)
            assertEquals(tempFile.name, result.displayName)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun readJson_rejectsOversizedFile() {
        val tempFile = File.createTempFile("trackr-big-", ".json")
        try {
            tempFile.writeBytes(ByteArray(RuleValidator.MAX_RULE_BYTES + 1) { 'a'.code.toByte() })
            val result = RuleFileIntents.readJson(context, Uri.fromFile(tempFile))
            assertTrue(result is PendingRuleImport.Error)
            assertTrue((result as PendingRuleImport.Error).message.contains("上限"))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun readJson_rejectsBlankFile() {
        val tempFile = File.createTempFile("trackr-empty-", ".json")
        try {
            tempFile.writeText("   \n  ")
            val result = RuleFileIntents.readJson(context, Uri.fromFile(tempFile))
            assertTrue(result is PendingRuleImport.Error)
            assertTrue((result as PendingRuleImport.Error).message.contains("为空"))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun readJson_rejectsPrivateAppFileAndOwnFileProvider() {
        val privateFile = File(context.filesDir, "secret.json").apply { writeText("""{"secret":true}""") }
        try {
            val fileResult = RuleFileIntents.readJson(context, Uri.fromFile(privateFile))
            assertTrue(fileResult is PendingRuleImport.Error)
            assertTrue((fileResult as PendingRuleImport.Error).message.contains("内部文件"))
        } finally {
            privateFile.delete()
        }

        val ownProviderUri = Uri.parse("content://${context.packageName}.fileprovider/cache/diagnostics/log.json")
        val providerResult = RuleFileIntents.readJson(context, ownProviderUri)
        assertTrue(providerResult is PendingRuleImport.Error)
        assertTrue((providerResult as PendingRuleImport.Error).message.contains("内部文件"))
    }
}
