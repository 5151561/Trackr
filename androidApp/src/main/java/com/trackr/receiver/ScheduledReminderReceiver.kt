package com.trackr.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.core.app.NotificationCompat
import com.trackr.core.data.repository.RealtimeRepository
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.data.repository.WatchTogetherPoller
import com.trackr.core.domain.arrival.ArrivalRules
import com.trackr.core.domain.coroutines.suspendRunCatching
import com.trackr.core.domain.platform.ReminderAlarms
import com.trackr.core.domain.platform.TrackingController
import com.trackr.core.domain.tracking.ScheduledReminderEndTime
import com.trackr.core.domain.tracking.WatchPollPlan
import com.trackr.core.domain.tracking.WatchTogetherRoute
import com.trackr.core.model.AlertThreshold
import com.trackr.core.model.LineOperatingState
import com.trackr.core.model.ScheduledReminder
import com.trackr.core.model.TrackingTarget
import com.trackr.core.model.TransitCity
import com.trackr.core.model.resolveLineCity
import com.trackr.core.model.TransitGroup
import com.trackr.core.navigation.deeplink.DeepLinkUris
import com.trackr.data.repository.IRouteGroupRepository
import com.trackr.data.repository.IScheduledReminderRepository
import com.trackr.deeplink.DeepLinkIntents
import com.trackr.di.AppScopeQualifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.trackr.service.NotificationThemes
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * 定时提醒闹钟触发接收器
 * 到点后台执行单次线路实时状态拉取，并在通知栏发提醒和「开始追踪」按钮
 */
class ScheduledReminderReceiver : BroadcastReceiver(), KoinComponent {

    private val realtime: RealtimeRepository by inject()
    private val reminderRepository: IScheduledReminderRepository by inject()
    private val groupRepository: IRouteGroupRepository by inject()
    private val settings: SettingsRepository by inject()
    private val reminderScheduler: ReminderAlarms by inject()
    private val appScope: CoroutineScope by inject(AppScopeQualifier)
    private val trackingController: TrackingController by inject()

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != ACTION_TRIGGER_REMINDER && action != ACTION_START_TRACKING_NOW) {
            return
        }

        val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID).orEmpty()
        if (reminderId.isEmpty()) return

        if (action == ACTION_START_TRACKING_NOW) {
            handleStartTrackingNow(context, reminderId)
            return
        }

        val pendingResult = goAsync()
        // 使用应用级作用域在 IO 线程执行
        appScope.launch(Dispatchers.IO) {
            try {
                handleReminderTrigger(context, reminderId)
            } catch (e: Exception) {
                Log.e(TAG, "Error processing scheduled reminder $reminderId", e)
            } finally {
                pendingResult?.finish()
            }
        }
    }

    @VisibleForTesting
    internal suspend fun handleReminderTrigger(context: Context, reminderId: String) {
        val reminder = reminderRepository.getReminderById(reminderId) ?: return
        if (!reminder.enabled) return

        // 1. 路线 / 一起等定时提醒：先查找对应路线（已被删除时不再续排，改为禁用并取消闹钟）
        val routeGroup = if (reminder.isRouteReminder) {
            val group = groupRepository.getGroupById(reminder.routeGroupId!!)
            if (group == null) {
                suspendRunCatching { reminderRepository.toggleReminder(reminder.id, false) }
                    .onFailure {
                        Log.w(TAG, "Failed to disable orphaned route reminder ${reminder.id}", it)
                        reminderScheduler.cancel(reminder.id)
                    }
                return
            }
            group
        } else {
            null
        }

        // 2. 处理下一次调度
        if (reminder.isOneTime) {
            // 一次性提醒触发后置为未启用
            reminderRepository.toggleReminder(reminder.id, false)
        } else {
            // 周期性提醒重新安排下一个周期
            reminderScheduler.schedule(reminder)
        }

        // 3. 如果配置了到点自动追踪，仅在精确闹钟（享有后台启动前台服务豁免）触发时直接拉起前台服务；
        //    若已超过设定的结束时间（例如系统休眠延迟触发），不再自动拉起追踪；
        //    非精确闹钟或启动被系统拒绝时降级为带「开始追踪」按钮的普通提醒通知（通知按钮点击享有豁免）
        var autoStartFallback = false
        if (reminder.autoStartLiveTracking) {
            val nowMillis = System.currentTimeMillis()
            val pastScheduledEnd = reminder.hasEndTime &&
                ScheduledReminderEndTime.calculateEndAtMillis(reminder, nowMillis) == null
            if (!pastScheduledEnd) {
                if (shouldAutoStartTracking(reminder, reminderScheduler.canScheduleExact()) &&
                    tryStartTracking(reminder, routeGroup, nowMillis = nowMillis)
                ) {
                    return
                }
                autoStartFallback = true
            }
        }

        // 4. 否则拉取单次实时公交数据并弹出通知卡片
        val (summaryText, contentText) = if (routeGroup != null) {
            fetchRouteReminderSummary(reminder, routeGroup)
        } else {
            fetchSingleLineReminderSummary(reminder)
        }

        val finalContent = if (autoStartFallback) {
            "$contentText\n系统没让自动开始追踪，点「开始追踪」"
        } else {
            contentText
        }
        showReminderNotification(context, reminder, summaryText, finalContent)
    }

    private suspend fun fetchSingleLineReminderSummary(reminder: ScheduledReminder): Pair<String, String> {
        val city = resolveLineCity(
            selected = settings.selectedCity.value,
            cityId = reminder.cityId,
            cityName = reminder.cityName,
            mygolbsCityCode = reminder.mygolbsCityCode
        )

        val detailResult = withTimeoutOrNull(8_000L) {
            realtime.getLineDetail(
                city = city,
                lineId = reminder.lineId,
                targetOrder = reminder.targetOrder,
                stationId = reminder.targetStopId,
                source = reminder.dataSourceType,
                lineNameHint = reminder.lineName,
                directionHint = reminder.direction
            )
        }

        if (detailResult != null && detailResult.isSuccess) {
            val detail = detailResult.getOrNull()
            if (detail != null) {
                val candidateBuses = detail.buses.filter { it.order <= reminder.targetOrder }
                val bestBus = candidateBuses.maxByOrNull { it.order.toFloat() + it.segmentProgress }

                if (bestBus != null) {
                    val stopsAway = (reminder.targetOrder - bestBus.order).coerceAtLeast(0)
                    val eta = if (bestBus.etaSeconds > 0) {
                        "${(bestBus.etaSeconds + 59) / 60} 分钟"
                    } else {
                        val estMinutes = (stopsAway * 2.5).toInt().coerceAtLeast(1)
                        "约 $estMinutes 分钟"
                    }

                    val summaryText = if (stopsAway == 0) {
                        "即将进站"
                    } else {
                        "距目标站还有 $stopsAway 站 ($eta)"
                    }

                    val currentStopName = detail.stops.find { it.order == bestBus.order }?.name
                    val contentText = if (!currentStopName.isNullOrBlank()) {
                        "最近车辆已到达【$currentStopName】，目标站：${reminder.targetStopName}"
                    } else {
                        "目标站：${reminder.targetStopName}，请注意出门候车"
                    }
                    return summaryText to contentText
                } else {
                    val summaryText = when (detail.operatingState) {
                        LineOperatingState.WAITING -> "等待发车 (首班 ${detail.line.firstTime})"
                        LineOperatingState.ENDED -> "今日运营已结束"
                        LineOperatingState.SUSPENDED -> "线路临时停运"
                        else -> "暂无在途车辆"
                    }
                    val contentText = "开往 ${reminder.endStopName} · 目标站：${reminder.targetStopName}"
                    return summaryText to contentText
                }
            }
        }
        return "定时提醒到点了" to "点击打开【${reminder.lineName}】查看实时到站动态"
    }

    private suspend fun fetchRouteReminderSummary(
        reminder: ScheduledReminder,
        group: TransitGroup
    ): Pair<String, String> {
        val watchTarget = WatchTogetherRoute.watchTargetOf(group, currentAlertThreshold())
        if (watchTarget != null) {
            val city = TransitCity(
                cityId = watchTarget.cityId,
                cityName = watchTarget.cityName,
                mygolbsCityCode = watchTarget.mygolbsCityCode.ifBlank { null }
            )
            val poll = withTimeoutOrNull(8_000L) {
                WatchTogetherPoller(realtime).poll(watchTarget, WatchPollPlan.Stop(watchTarget.lines), city).getOrNull()
            }
            val lineNames = watchTarget.lines.joinToString("、") { it.lineName }
            if (poll != null) {
                data class ArrivalPick(val lineName: String, val stopsAway: Int, val etaSeconds: Int, val arrived: Boolean)
                val best = watchTarget.lines.mapNotNull { line ->
                    val buses = poll.lines[line.lineId]?.buses.orEmpty().filter { it.order <= line.stopOrder }
                    val nearest = buses.maxByOrNull { it.order.toFloat() + it.segmentProgress } ?: return@mapNotNull null
                    val stopsAway = (line.stopOrder - nearest.order).coerceAtLeast(0)
                    val arrived = ArrivalRules.isBusArrivedAtOrder(line.stopOrder, nearest)
                    ArrivalPick(line.lineName, stopsAway, nearest.etaSeconds, arrived)
                }.minByOrNull { pick ->
                    when {
                        pick.arrived -> -1L
                        pick.etaSeconds > 0 -> pick.etaSeconds.toLong()
                        else -> pick.stopsAway.toLong() * 120L + 60L
                    }
                }
                if (best != null) {
                    val eta = if (best.etaSeconds > 0) "${(best.etaSeconds + 59) / 60} 分钟" else "约 ${(best.stopsAway * 2.5).toInt().coerceAtLeast(1)} 分钟"
                    val summary = if (best.arrived || best.stopsAway == 0) {
                        "${best.lineName} 即将进站"
                    } else {
                        "${best.lineName} 还有 ${best.stopsAway} 站 ($eta)"
                    }
                    return summary to "${watchTarget.stopName} 一起等：$lineNames"
                }
                return "暂无在途车辆" to "${watchTarget.stopName} 一起等：$lineNames"
            }
            return "定时提醒到点了" to "${watchTarget.stopName} 一起等：$lineNames"
        }

        // 普通多程路线：查询第 1 程主线路
        val firstLeg = group.legs.firstOrNull()
        val primary = firstLeg?.primaryLine
        if (firstLeg != null && primary != null && primary.lineId.isNotBlank() && primary.fromStopOrder > 0) {
            val singleView = reminder.copy(
                cityId = primary.cityId.ifBlank { reminder.cityId },
                cityName = primary.cityName.ifBlank { reminder.cityName },
                lineId = primary.lineId,
                lineName = primary.lineName,
                direction = primary.direction,
                endStopName = primary.endStopName,
                targetStopId = firstLeg.fromStopId,
                targetStopName = firstLeg.fromStopName,
                targetOrder = primary.fromStopOrder,
                dataSourceType = primary.source,
                mygolbsCityCode = primary.mygolbsCityCode ?: reminder.mygolbsCityCode
            )
            return fetchSingleLineReminderSummary(singleView)
        }
        return "定时提醒到点了" to "点击打开【${group.name}】查看实时到站动态"
    }

    private fun currentAlertThreshold(): Int =
        runCatching { settings.alertThresholdStops.value }.getOrDefault(AlertThreshold.DEFAULT_STOPS)

    private fun showReminderNotification(
        context: Context,
        reminder: ScheduledReminder,
        titleSummary: String,
        content: String
    ) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        ensureNotificationChannel(context, notificationManager)

        // 点击通知跳转路线详情（trackr://route）或线路详情（trackr://line）
        val targetUri = reminder.routeGroupId?.takeIf { it.isNotBlank() }?.let(DeepLinkUris::route)
            ?: DeepLinkUris.line(
                cityId = reminder.cityId,
                lineId = reminder.lineId,
                source = reminder.dataSourceType,
                stopId = reminder.targetStopId,
                targetOrder = reminder.targetOrder,
                lineName = reminder.lineName
            )
        val openAppIntent = DeepLinkIntents.activityIntent(
            context,
            targetUri
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            reminder.id.hashCode(),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 快捷按钮：开始追踪
        val startTrackingIntent = Intent(context, ScheduledReminderReceiver::class.java).apply {
            action = ACTION_START_TRACKING_NOW
            putExtra(EXTRA_REMINDER_ID, reminder.id)
        }
        val startTrackingPendingIntent = PendingIntent.getBroadcast(
            context,
            reminder.id.hashCode() + 1,
            startTrackingIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val theme = NotificationThemes(settings).current(context)

        val bigText = if (reminder.isRouteReminder) {
            content
        } else {
            "$content\n开往：${reminder.endStopName}"
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_SCHEDULED)
            .setSmallIcon(theme.icon)
            .setColor(theme.accent)
            .setContentTitle("${reminder.lineName} · $titleSummary")
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(contentPendingIntent)
            .setAutoCancel(true)
            .addAction(
                theme.icon,
                "开始追踪",
                startTrackingPendingIntent
            )
            .build()

        notificationManager.notify(NOTIFICATION_BASE_ID + reminder.id.hashCode() % 10000, notification)
    }

    @VisibleForTesting
    internal fun handleStartTrackingNow(context: Context, reminderId: String) {
        val reminder = reminderRepository.getReminderById(reminderId) ?: return
        val group = reminder.routeGroupId?.takeIf { it.isNotBlank() }?.let(groupRepository::getGroupById)
        // 通知按钮点击享有后台启动前台服务豁免，这里仍兜底捕获异常避免崩溃
        if (!tryStartTracking(reminder, group)) return

        // 关闭快报通知（启动失败时保留通知，方便用户重试）
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(NOTIFICATION_BASE_ID + reminder.id.hashCode() % 10000)
    }

    /**
     * 尝试为提醒开始追踪（经 [TrackingController.start]：会话写进仓库后启动前台服务）。
     * Android 12+ 后台受限时启动前台服务会被拒（ForegroundServiceStartNotAllowedException），
     * 此时 [TrackingController.start] 返回 false、不留下会话，由调用方降级为通知。
     * 这里仍兜底捕获异常避免崩溃。
     */
    internal fun tryStartTracking(
        reminder: ScheduledReminder,
        routeGroup: TransitGroup? = null,
        nowMillis: Long = System.currentTimeMillis(),
        starter: (TrackingTarget) -> Boolean = trackingController::start
    ): Boolean {
        val target = trackingTargetFor(reminder, routeGroup, currentAlertThreshold(), nowMillis) ?: return false
        return try {
            starter(target).also { started ->
                if (!started) Log.w(TAG, "Cannot start tracking service for ${reminder.id}")
            }
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Cannot start tracking service for ${reminder.id}", e)
            false
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot start tracking service for ${reminder.id}", e)
            false
        }
    }

    private fun ensureNotificationChannel(context: Context, notificationManager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = notificationManager.getNotificationChannel(CHANNEL_ID_SCHEDULED)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID_SCHEDULED,
                    CHANNEL_NAME_SCHEDULED,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "定时推送用户关心的通勤公交到站状态"
                    enableVibration(true)
                    setShowBadge(true)
                }
                notificationManager.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        private const val TAG = "ScheduledReminderRx"

        const val ACTION_TRIGGER_REMINDER = "com.trackr.action.TRIGGER_REMINDER"
        const val ACTION_START_TRACKING_NOW = "com.trackr.action.START_TRACKING_NOW"
        const val EXTRA_REMINDER_ID = "extra_reminder_id"

        /**
         * 到点是否直接拉起前台追踪服务：只有配置了自动追踪且本次为精确闹钟时才直接启动。
         * Android 12+ 未授予精确闹钟权限时闹钟以非精确方式触发，不享有后台启动前台服务的豁免。
         */
        internal fun shouldAutoStartTracking(reminder: ScheduledReminder, canScheduleExact: Boolean): Boolean {
            return reminder.autoStartLiveTracking && canScheduleExact
        }

        /** 提醒对应的追踪目标：单线路、收藏的一起等、或多程路线 */
        internal fun trackingTargetFor(
            reminder: ScheduledReminder,
            routeGroup: TransitGroup? = null,
            alertThresholdStops: Int = AlertThreshold.DEFAULT_STOPS,
            nowMillis: Long = System.currentTimeMillis()
        ): TrackingTarget? {
            val autoStopAtMillis = if (reminder.hasEndTime) {
                ScheduledReminderEndTime.calculateEndAtMillis(reminder, nowMillis)
            } else {
                null
            }
            if (reminder.isRouteReminder) {
                val group = routeGroup ?: return null
                return WatchTogetherRoute.watchTargetOf(group, alertThresholdStops)
                    ?.copy(autoStopAtMillis = autoStopAtMillis)
                    ?: TrackingTarget.Route(
                        group = group,
                        startLeg = 0,
                        alertThresholdStops = alertThresholdStops,
                        autoStopAtMillis = autoStopAtMillis
                    )
            }
            return TrackingTarget.SingleLine(
                cityId = reminder.cityId,
                cityName = reminder.cityName,
                lineId = reminder.lineId,
                lineName = reminder.lineName,
                lineNo = reminder.lineName,
                endStopName = reminder.endStopName,
                targetStopId = reminder.targetStopId,
                targetStopName = reminder.targetStopName,
                targetOrder = reminder.targetOrder,
                totalStops = reminder.totalStops,
                alertThresholdStops = alertThresholdStops,
                source = reminder.dataSourceType,
                mygolbsCityCode = reminder.mygolbsCityCode.orEmpty(),
                direction = reminder.direction,
                autoStopAtMillis = autoStopAtMillis
            )
        }

        private const val CHANNEL_ID_SCHEDULED = "channel_transit_scheduled"
        private const val CHANNEL_NAME_SCHEDULED = "通勤定时到站提醒"
        internal const val NOTIFICATION_BASE_ID = 20000
    }
}
