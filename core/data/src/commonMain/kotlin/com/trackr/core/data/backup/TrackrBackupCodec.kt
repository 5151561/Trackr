package com.trackr.core.data.backup

import com.trackr.core.model.TrackrBackup
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * Trackr 备份 JSON 编解码与格式校验。
 */
object TrackrBackupCodec {

    /** 导入和导出共用同一 UTF-8 字节上限。 */
    const val MAX_BACKUP_BYTES: Int = 4 * 1024 * 1024

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun encode(backup: TrackrBackup): String {
        val text = json.encodeToString(TrackrBackup.serializer(), backup)
        require(text.encodeToByteArray().size <= MAX_BACKUP_BYTES) {
            "备份超过 4 MB，请减少勾选的内容，分批导出"
        }
        return text
    }

    fun parse(rawText: String): BackupParseResult {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return BackupParseResult.Error("备份内容为空")
        }
        val sizeBytes = trimmed.encodeToByteArray().size
        if (sizeBytes > MAX_BACKUP_BYTES) {
            return BackupParseResult.Error("备份文件超过 ${MAX_BACKUP_BYTES / (1024 * 1024)} MB 上限")
        }

        val root = try {
            json.parseToJsonElement(trimmed) as? JsonObject
        } catch (e: Exception) {
            return BackupParseResult.Error("不是合法的 JSON 格式：${e.message ?: "解析失败"}")
        } ?: return BackupParseResult.Error("备份文件根节点必须是 JSON 对象")

        val format = (root["format"] as? JsonPrimitive)?.content
        if (format != TrackrBackup.FORMAT_ID) {
            return BackupParseResult.Error("不是 Trackr 备份文件（缺少或无法识别的 format 字段）")
        }

        val schemaVersion = (root["schemaVersion"] as? JsonPrimitive)?.intOrNull
            ?: return BackupParseResult.Error("备份文件缺少有效的 schemaVersion")
        if (schemaVersion < 1) {
            return BackupParseResult.Error("无效的备份版本号：$schemaVersion")
        }
        if (schemaVersion > TrackrBackup.CURRENT_SCHEMA_VERSION) {
            return BackupParseResult.Error("备份版本（v$schemaVersion）高于当前应用支持的版本，请升级追客后再导入")
        }

        val backup = try {
            json.decodeFromString(TrackrBackup.serializer(), trimmed)
        } catch (e: Exception) {
            return BackupParseResult.Error("备份内容解析失败：${e.message ?: "字段格式不正确"}")
        }

        val summary = BackupSummary.from(backup)
        if (!summary.hasDataSource && !summary.hasFavorites && !summary.hasReminders && !summary.hasPreferences) {
            return BackupParseResult.Error("备份文件中没有可恢复的数据")
        }

        return BackupParseResult.Success(backup = backup, summary = summary)
    }
}
