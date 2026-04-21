package com.example.sdkcollectorlab.data

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.media.AudioManager
import android.media.MediaDrm
import android.os.Debug
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.net.TrafficStats
import android.provider.Settings
import android.telephony.TelephonyManager
import android.text.format.DateFormat
import android.view.accessibility.AccessibilityManager
import android.view.InputDevice
import android.view.Surface
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.serialization.Serializable
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

private const val KEY_STARTED_ONCE = "started_once"
private const val KEY_START_COUNT = "start_count"
private const val KEY_BOOT_COUNT = "boot_count"
private const val KEY_BOOT_MARKER = "boot_marker"
private const val KEY_COLLECTION_COUNT = "collection_count"
private const val KEY_LOCAL_ID = "local_id"
private val WIDEVINE_UUID: UUID = UUID(-0x121074568629b532L, -0x5c37d8232ae2de13L)

interface FieldCollector {
    suspend fun collect(spec: ExperimentSpec): FieldCollectionResult
}

@Serializable
data class FieldCollectionResult(
    val fieldResults: List<FieldResult>,
    val summaryMessage: String,
    val debugTrace: InteractionDebugTrace? = null,
)

class AndroidSystemFieldCollector(
    private val appContext: Context,
    private val activityProvider: () -> Activity?,
    private val permissionsProvider: () -> List<PermissionStatus>,
    private val networkProvider: () -> NetworkStatus,
    private val isForegroundProvider: () -> Boolean,
    private val interactionRecorder: InteractionSignalRecorder,
    private val pageSessionProvider: () -> PageSessionSnapshot,
) : FieldCollector {
    private val collectorInitTime = System.currentTimeMillis()
    private val runtimePrefs = appContext.getSharedPreferences("collector_runtime", Context.MODE_PRIVATE)
    private val packageManager = appContext.packageManager
    private val clipboardManager = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val telephonyManager =
        appContext.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val keyguardManager = appContext.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    private val accessibilityManager =
        appContext.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val currentBootMarker = System.currentTimeMillis() - SystemClock.elapsedRealtime()
    private var currentCollectionCount: Int = runtimePrefs.getInt(KEY_COLLECTION_COUNT, 0)

    init {
        ensureRuntimeState()
    }

    suspend fun availabilityFor(descriptor: FieldDescriptor): String {
        if (!descriptor.implemented) return "未支持"
        if (descriptor.minSdk != null && Build.VERSION.SDK_INT < descriptor.minSdk) return "系统版本过低"
        if (descriptor.requiredPermission != null && !hasPermission(descriptor.requiredPermission)) return "需要权限"
        if (descriptor.requiresForeground && !isForegroundProvider()) return "需要前台"
        return "可用"
    }

    override suspend fun collect(spec: ExperimentSpec): FieldCollectionResult {
        currentCollectionCount = runtimePrefs.getInt(KEY_COLLECTION_COUNT, 0) + 1
        runtimePrefs.edit().putInt(KEY_COLLECTION_COUNT, currentCollectionCount).apply()
        val interactionSnapshot = interactionRecorder.snapshot()
        val pageSessionSnapshot = pageSessionProvider()
        val selected = spec.selectedFieldKeys
            .distinct()
            .mapNotNull(FieldCatalog::descriptor)

        val fieldResults = selected.map { descriptor ->
            collectDescriptor(descriptor, spec, interactionSnapshot, pageSessionSnapshot)
        }
        val successCount = fieldResults.count { it.status == FieldValueStatus.VALUE || it.status == FieldValueStatus.EMPTY }
        val issueCount = fieldResults.size - successCount
        interactionRecorder.resetWindow()
        return FieldCollectionResult(
            fieldResults = fieldResults,
            summaryMessage = "已读取 ${fieldResults.size} 个字段，成功 $successCount，异常/受限 $issueCount。",
            debugTrace = buildInteractionDebugTrace(spec, interactionSnapshot, pageSessionSnapshot, fieldResults),
        )
    }

    private fun collectDescriptor(
        descriptor: FieldDescriptor,
        spec: ExperimentSpec,
        interactionSnapshot: InteractionSnapshot,
        pageSessionSnapshot: PageSessionSnapshot,
    ): FieldResult {
        if (!descriptor.implemented) {
            return descriptor.toResult(FieldValueStatus.UNAVAILABLE, detail = "未实现")
        }
        if (descriptor.minSdk != null && Build.VERSION.SDK_INT < descriptor.minSdk) {
            return descriptor.toResult(FieldValueStatus.UNAVAILABLE, detail = "需 Android ${descriptor.minSdk}+")
        }
        if (descriptor.requiredPermission != null && !hasPermission(descriptor.requiredPermission)) {
            return descriptor.toResult(
                FieldValueStatus.PERMISSION_REQUIRED,
                detail = descriptor.requiredPermission.substringAfterLast('.'),
            )
        }
        if (descriptor.requiresForeground && !isForegroundProvider()) {
            return descriptor.toResult(FieldValueStatus.UNAVAILABLE, detail = "需要前台")
        }

        return runCatching { resolveValue(descriptor.key, spec, interactionSnapshot, pageSessionSnapshot) }.fold(
            onSuccess = { resolved ->
                descriptor.toResult(
                    status = resolved.status,
                    value = resolved.value,
                    detail = resolved.detail,
                )
            },
            onFailure = { throwable ->
                descriptor.toResult(FieldValueStatus.ERROR, detail = throwable.message ?: "读取失败")
            },
        )
    }

    private fun resolveValue(
        key: String,
        spec: ExperimentSpec,
        interactionSnapshot: InteractionSnapshot,
        pageSessionSnapshot: PageSessionSnapshot,
    ): ResolvedFieldValue {
        return when (key) {
            "page.name" -> stringValue(pageSessionSnapshot.pageName)
                .copy(detail = "汇总方式=LAST / 判定对象=关键页面会话 / 统计窗口=当前页面会话")
            "page.sessionStartTs" -> timestampValue(pageSessionSnapshot.sessionStartTs, "当前页面会话未开始", detail = "汇总方式=LAST / 判定对象=关键页面会话 / 统计窗口=当前页面会话")
            "page.submitTs" -> timestampValue(pageSessionSnapshot.submitTs, "当前页面会话尚未提交", detail = "汇总方式=LAST / 判定对象=关键页面会话 / 统计窗口=当前页面会话")
            "page.sessionDurationMs" -> longValue(pageSessionSnapshot.sessionDurationMs, "当前页面会话未开始", detail = "汇总方式=STATS / 判定对象=关键页面会话 / 统计窗口=当前页面会话")
            "page.entrySource" -> stringValue(pageSessionSnapshot.entrySource)
                .copy(detail = "汇总方式=LAST / 判定对象=关键页面会话 / 统计窗口=当前页面会话")
            "page.submitButtonClickTs" -> timestampValue(pageSessionSnapshot.submitButtonClickTs, "当前页面会话尚未提交", detail = "汇总方式=LAST / 判定对象=提交按钮 / 统计窗口=当前页面会话")
            "page.submitTriggeredWithoutTouch" -> eventBooleanValue(
                pageSessionSnapshot.submitTriggeredWithoutTouch == true,
                pageSessionSnapshot.submitTriggeredWithoutTouch != null,
                "当前页面会话尚未提交",
                detail = "汇总方式=ANY / 判定对象=提交按钮 / 统计窗口=当前页面会话",
            )
            "page.activeInputCount" -> stringValue(pageSessionSnapshot.activeInputCount.toString())
                .copy(detail = "汇总方式=COUNT / 判定对象=焦点输入对象 / 统计窗口=当前页面会话")
            "clipboard.hasPrimaryClip" -> booleanValue(clipboardManager.hasPrimaryClip())
            "clipboard.itemCount" -> stringValue(clipboardManager.primaryClip?.itemCount?.toString())
            "clipboard.mimeTypes" -> stringValue(clipMimeTypes())
            "clipboard.textLength" -> stringValue(clipboardText()?.length?.toString())
            "clipboard.timestamp",
            "clipboard.lastWriteTime",
            "clipboard.copyTime" -> ResolvedFieldValue(
                FieldValueStatus.UNAVAILABLE,
                detail = "Android Clipboard API 未公开剪贴板写入时间，当前版本无法稳定获取",
            )
            "clipboard.hasText" -> booleanValue(!clipboardText().isNullOrEmpty())
            "clipboard.label" -> stringValue(clipboardManager.primaryClipDescription?.label?.toString())
            "clipboard.summary" -> stringValue(clipboardSummary())

            "device.brand" -> stringValue(Build.BRAND)
            "device.model" -> stringValue(Build.MODEL)
            "device.manufacturer" -> stringValue(Build.MANUFACTURER)
            "device.device" -> stringValue(Build.DEVICE)
            "device.product" -> stringValue(Build.PRODUCT)
            "system.platform" -> stringValue("Android")
            "device.board" -> stringValue(Build.BOARD)
            "device.buildFingerprint" -> stringValue(Build.FINGERPRINT)
            "device.buildDisplayRom" -> stringValue(Build.DISPLAY)
            "system.sdkInt" -> stringValue(Build.VERSION.SDK_INT.toString())
            "system.release" -> stringValue(Build.VERSION.RELEASE)
            "system.incremental" -> stringValue(Build.VERSION.INCREMENTAL)
            "system.securityPatch" -> stringValue(Build.VERSION.SECURITY_PATCH.takeIf { it.isNotBlank() })
            "device.hardware" -> stringValue(Build.HARDWARE)
            "device.cpuCores" -> stringValue(Runtime.getRuntime().availableProcessors().toString())
            "device.cameraNum" -> stringValue(cameraCountSummary())
            "system.locale" -> stringValue(Locale.getDefault().toLanguageTag())
            "system.language" -> stringValue(Locale.getDefault().language)
            "system.country" -> stringValue(Locale.getDefault().country)
            "system.timezone" -> stringValue(TimeZone.getDefault().id)
            "system.bootTimeSummary" -> stringValue(formatDuration(SystemClock.elapsedRealtime()))
            "system.is24HourFormat" -> booleanValue(DateFormat.is24HourFormat(appContext))

            "app.packageName" -> stringValue(appContext.packageName)
            "app.versionName" -> stringValue(packageInfo().versionName)
            "app.versionCode" -> stringValue(PackageInfoCompat.getLongVersionCode(packageInfo()).toString())
            "app.apkPath" -> stringValue(appContext.packageCodePath)
            "app.activityReferrer" -> stringValue(activityProvider()?.referrer?.toString())
            "app.firstInstallTime" -> stringValue(formatTime(packageInfo().firstInstallTime))
            "app.lastUpdateTime" -> stringValue(formatTime(packageInfo().lastUpdateTime))
            "app.targetSdk" -> stringValue(appContext.applicationInfo.targetSdkVersion.toString())
            "app.minSdk" -> stringValue(appContext.applicationInfo.minSdkVersion.toString())
            "app.processName" -> stringValue(appContext.applicationInfo.processName ?: "unknown")
            "app.isDebuggable" -> booleanValue((appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0)

            "identity.deviceId" -> deviceIdValue()
            "identity.androidId" -> androidIdValue()
            "identity.localId" -> localIdValue()
            "identity.oaid" -> ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前版本未接入 OAID 读取")
            "identity.drmId" -> drmIdValue()

            "network.type" -> stringValue(networkProvider().transport)
            "network.isConnected" -> booleanValue(networkProvider().connected)
            "network.isMetered" -> booleanValue(connectivityManager.isActiveNetworkMetered)
            "network.carrier" -> stringValue(telephonyManager.networkOperatorName.takeIf { it.isNotBlank() })
            "network.countryIso" -> stringValue(
                telephonyManager.networkCountryIso.takeIf { it.isNotBlank() }
                    ?: telephonyManager.simCountryIso.takeIf { it.isNotBlank() },
            )
            "network.ipSample" -> stringValue(ipSample())
            "network.cardType" -> stringValue(networkCardType())
            "network.wifiIp" -> stringValue(interfaceIpv4Address("wlan0"))
            "network.sourceIp" -> stringValue(activeSourceIp())
            "network.oneIpInfo" -> stringValue(oneIpInfo())
            "network.hasProxy" -> booleanValue(hasProxyConfigured())
            "network.proxy" -> stringValue(proxySummary())
            "network.oneRiskNoSim" -> booleanValue(telephonyManager.simState == TelephonyManager.SIM_STATE_ABSENT)
            "network.link.wlan0" -> networkLinkSummary("wlan0")
            "network.dnsCount" -> stringValue(linkPropertiesDnsCount())
            "network.routeCount" -> stringValue(linkPropertiesRouteCount())
            "network.routerMac" -> ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "Android 受限，无法稳定获取路由器 MAC")
            "network.localIpList" -> stringValue(localIpList())
            "network.wrx" -> trafficBytesValue(wifiRxBytes())
            "network.wtx" -> trafficBytesValue(wifiTxBytes())
            "network.arx" -> trafficBytesValue(TrafficStats.getTotalRxBytes())
            "network.atx" -> trafficBytesValue(TrafficStats.getTotalTxBytes())
            "network.mrx" -> trafficBytesValue(TrafficStats.getMobileRxBytes())
            "network.mtx" -> trafficBytesValue(TrafficStats.getMobileTxBytes())
            "network.amrx" -> trafficBytesValue(TrafficStats.getUidRxBytes(Process.myUid()))
            "network.transportSummary" -> stringValue(networkTransportSummary())
            "network.roaming" -> booleanValue(telephonyManager.isNetworkRoaming)
            "network.simStateSummary" -> stringValue(simStateSummary())

            "screen.orientation" -> stringValue(orientationSummary(appContext.resources.configuration.orientation))
            "screen.widthPx" -> stringValue(appContext.resources.displayMetrics.widthPixels.toString())
            "screen.heightPx" -> stringValue(appContext.resources.displayMetrics.heightPixels.toString())
            "screen.resolution" -> stringValue("${appContext.resources.displayMetrics.widthPixels}x${appContext.resources.displayMetrics.heightPixels}")
            "screen.density" -> stringValue(appContext.resources.displayMetrics.density.toString())
            "screen.densityDpi" -> stringValue(appContext.resources.displayMetrics.densityDpi.toString())
            "screen.refreshRate" -> stringValue(activityProvider()?.display?.refreshRate?.toString())
            "screen.rotation" -> stringValue(rotationSummary(activityProvider()?.display?.rotation))
            "screen.fontScale" -> stringValue(appContext.resources.configuration.fontScale.toString())
            "screen.nightMode" -> booleanValue(
                appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES,
            )

            "time.currentTimeMillis" -> stringValue(System.currentTimeMillis().toString())
            "time.serverTime" -> ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前无服务端时间来源")
            "time.appInitTime" -> stringValue(formatTime(collectorInitTime))
            "time.startTime" -> stringValue(formatTime(collectorInitTime))
            "time.startupTime" -> stringValue(formatTime(collectorInitTime))
            "time.runningDurationMs" -> stringValue((System.currentTimeMillis() - collectorInitTime).toString())
            "time.startupDurationMs" -> ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前未单独记录启动耗时")
            "time.bootTime" -> stringValue(formatTime(System.currentTimeMillis() - SystemClock.elapsedRealtime()))
            "time.elapsedRealtime" -> stringValue(SystemClock.elapsedRealtime().toString())
            "time.timezoneId" -> stringValue(TimeZone.getDefault().id)
            "time.offsetSummary" -> stringValue(offsetSummary())
            "time.locale" -> stringValue(Locale.getDefault().toLanguageTag())
            "time.dateFormatMode" -> stringValue(if (DateFormat.is24HourFormat(appContext)) "24小时制" else "12小时制")
            "time.calendarSummary" -> stringValue(calendarSummary())

            "context.packageName" -> stringValue(appContext.packageName)
            "context.activityName" -> stringValue(activityProvider()?.javaClass?.simpleName)
            "context.isForeground" -> booleanValue(isForegroundProvider())
            "context.lifecycleStateSummary" -> stringValue(if (isForegroundProvider()) "前台" else "后台")
            "context.windowFocus" -> booleanValue(activityProvider()?.hasWindowFocus() == true)
            "context.taskIdSummary" -> stringValue(activityProvider()?.taskId?.toString())
            "context.appTaskStateSummary" -> stringValue(appTaskStateSummary())
            "context.screenOn" -> booleanValue(powerManager.isInteractive)
            "context.lockedStateSummary" -> stringValue(if (keyguardManager.isKeyguardLocked) "已锁定" else "未锁定")
            "context.deviceLocked" -> booleanValue(keyguardManager.isDeviceLocked)

            "input.hasFocusView" -> booleanValue(activityProvider()?.currentFocus != null)
            "input.deviceSummary" -> stringValue(inputDeviceSummary())
            "input.inputMethodSummary" -> stringValue(
                Settings.Secure.getString(appContext.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                    ?.substringAfterLast('/'),
            )
            "input.editorInfoSummary" -> stringValue(activityProvider()?.currentFocus?.javaClass?.simpleName)
            "input.selectionSummary" -> stringValue(selectionSummary(activityProvider()))
            "input.textLengthSummary" -> stringValue(currentFocusText(activityProvider())?.length?.toString())
            "input.clipboardPossibleRelation" -> stringValue(clipboardRelationSummary(spec))

            "sensor.hasAccelerometer" -> booleanValue(hasSensor(Sensor.TYPE_ACCELEROMETER))
            "sensor.hasGyroscope" -> booleanValue(hasSensor(Sensor.TYPE_GYROSCOPE))
            "sensor.hasMagneticField" -> booleanValue(hasSensor(Sensor.TYPE_MAGNETIC_FIELD))
            "sensor.sensorCount" -> stringValue(sensorManager.getSensorList(Sensor.TYPE_ALL).size.toString())
            "sensor.availableSensorNamesSummary" -> stringValue(
                sensorManager.getSensorList(Sensor.TYPE_ALL).take(8).joinToString { it.name },
            )
            "sensor.hardwareSummary" -> stringValue(
                listOf(
                    "加速度计=${hasSensor(Sensor.TYPE_ACCELEROMETER)}",
                    "陀螺仪=${hasSensor(Sensor.TYPE_GYROSCOPE)}",
                    "磁场=${hasSensor(Sensor.TYPE_MAGNETIC_FIELD)}",
                ).joinToString(" / "),
            )

            "battery.level" -> stringValue(batteryLevel()?.toString())
            "battery.status" -> stringValue(batteryStatusSummary())
            "battery.charging" -> booleanValue(isCharging())
            "battery.temperatureSummary" -> stringValue(batteryTemperatureSummary())
            "battery.healthSummary" -> stringValue(batteryHealthSummary())
            "power.saveMode" -> booleanValue(powerManager.isPowerSaveMode)
            "power.interactive" -> booleanValue(powerManager.isInteractive)

            "memory.totalMemSummary" -> stringValue(formatBytes(memoryInfo().totalMem))
            "memory.lowMemory" -> booleanValue(memoryInfo().lowMemory)
            "storage.internalAvailableSummary" -> stringValue(storageSummary(appContext.filesDir.absolutePath).first)
            "storage.internalTotalSummary" -> stringValue(storageSummary(appContext.filesDir.absolutePath).second)
            "storage.externalMountedSummary" -> stringValue(Environment.getExternalStorageState())

            "settings.screenBrightnessSummary" -> stringValue(settingInt(Settings.System.SCREEN_BRIGHTNESS))
            "settings.autoBrightness" -> booleanValue(settingInt(Settings.System.SCREEN_BRIGHTNESS_MODE) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC.toString())
            "settings.autoRotateEnabled" -> booleanValue(settingInt(Settings.System.ACCELEROMETER_ROTATION) == "1")
            "settings.animatorDurationScaleSummary" -> stringValue(globalFloat("animator_duration_scale"))
            "settings.accessibilityEnabledSummary" -> booleanValue(
                Settings.Secure.getInt(appContext.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1,
            )
            "settings.developmentSettingsSummary" -> stringValue(globalInt("development_settings_enabled"))
            "device.microPhone" -> booleanValue(packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE))

            "security.safeStatus" -> stringValue(safeStatusSummary())
            "security.xposed" -> stringValue(if (hasXposedSignals()) "疑似存在 Xposed/LSPosed 线索" else "未发现明显 Xposed 线索")
            "security.frida" -> stringValue(if (hasFridaSignals()) "疑似存在 Frida 线索" else "未发现明显 Frida 线索")
            "security.creatorReplaced" -> ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前版本未接入 creator 替换检测")
            "security.doubleOpen" -> stringValue(if (isCloneLikeEnvironment()) "疑似双开/分身环境" else "未发现明显双开线索")
            "security.netStrategy" -> stringValue(networkStrategySummary())
            "security.asyncStatus" -> stringValue(asyncStatusSummary(spec))
            "security.weaponDecodeHeader.root" -> stringValue(if (isRootLikely()) "疑似 Root" else "未发现明显 Root 线索")
            "security.weaponDecodeHeader.hook" -> stringValue(hookSummary())
            "security.weaponDecodeHeader.simulator" -> stringValue(if (isEmulatorLikely()) "疑似模拟器" else "未发现明显模拟器线索")
            "security.weaponDecodeHeader.proxy" -> stringValue(proxySummary())
            "security.weaponDecodeHeader.hasPassword" -> booleanValue(keyguardManager.isDeviceSecure)
            "security.weaponDecodeHeader.sim" -> stringValue(simStateSummary())
            "security.weaponDecodeHeader.bootCount" -> stringValue(runtimePrefs.getInt(KEY_BOOT_COUNT, 1).toString())
            "security.weaponDecodeHeader.startCount" -> stringValue(runtimePrefs.getInt(KEY_START_COUNT, 1).toString())
            "security.weaponDecodeHeader.diskUsed" -> stringValue(internalUsedStorageSummary())
            "security.weaponDecodeHeader.weaponStatus" -> stringValue(weaponStatusSummary())
            "security.weaponDecodeHeader.isUsb" -> booleanValue(isUsbConnected())
            "security.weaponDecodeHeader.battery" -> stringValue(batteryLevel()?.toString())
            "security.weaponDecodeHeader.brightness" -> stringValue(settingInt(Settings.System.SCREEN_BRIGHTNESS))
            "security.weaponDecodeHeader.volume" -> stringValue(volumeSummary())
            "security.weaponDecodeHeader.colCount" -> stringValue(currentCollectionCount.toString())
            "security.weaponRisk" -> stringValue(weaponRiskSummary())

            "automation.accessibilityEnabled" -> booleanValue(accessibilityManager.isEnabled)
            "automation.accessibilityServiceCount" -> stringValue(enabledAccessibilityServices().size.toString())
            "automation.accessibilityServicesSummary" -> stringValue(enabledAccessibilityServicesSummary())
            "automation.enabledAccessibilityServicesRaw" -> stringValue(
                Settings.Secure.getString(
                    appContext.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                ),
            )
            "automation.touchExplorationEnabled" -> booleanValue(accessibilityManager.isTouchExplorationEnabled)
            "automation.overlayPermissionGranted" -> booleanValue(Settings.canDrawOverlays(appContext))
            "automation.overlaySummary" -> stringValue(overlaySummary())
            "automation.showTouchesEnabled" -> booleanValue(globalIntValue("show_touches") == 1)
            "automation.pointerLocationEnabled" -> booleanValue(systemIntValue("pointer_location") == 1)
            "automation.adbEnabledSummary" -> stringValue(if (globalIntValue(Settings.Global.ADB_ENABLED) == 1) "开启" else "关闭")
            "automation.screenReaderLikely" -> stringValue(screenReaderLikelySummary())
            "automation.controlRiskSummary" -> stringValue(controlRiskSummary())
            "automation.pressureDataSupportSummary" -> ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前版本未接入按压数据采集")
            "automation.touchTraceSupportSummary" -> ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前版本未接入屏幕轨迹采集")

            "accessibility.enabled" -> ResolvedFieldValue(
                FieldValueStatus.VALUE,
                value = accessibilityManager.isEnabled.toString(),
                detail = if (accessibilityManager.isEnabled) "检测结果：辅助功能已开启" else "检测结果：辅助功能未开启",
            )
            "accessibility.enabledServiceCount" -> stringValue(enabledAccessibilityServices().size.toString())
            "accessibility.enabledServicePkgs" -> stringValue(enabledAccessibilityServicePackages())
            "accessibility.installedServiceCount" -> stringValue(installedAccessibilityServices().size.toString())
            "accessibility.hasGestureCapableService" -> booleanValue(hasGestureCapableService())
            "accessibility.hasOverlayLikeService" -> booleanValue(hasOverlayLikeService())
            "accessibility.serviceSummary" -> stringValue(enabledAccessibilityServicesSummary())
            "automation.accessibilityActionCount" -> eventCountValue(
                interactionSnapshot.accessibilityActionCount,
                "当前无无触摸点击样本",
                sampleCount = interactionSnapshot.clickCount,
                detail = "汇总方式=COUNT / 统计窗口=本轮实验窗口 / 判定对象=点击事件",
            )
            "automation.accessibilityFocusJumpCount" -> eventCountValue(
                interactionSnapshot.accessibilityFocusJumpCount,
                "当前无无触摸焦点跳转样本",
                sampleCount = if (interactionSnapshot.lastFocusChangeTs != null) 1 else 0,
                detail = "汇总方式=COUNT / 统计窗口=本轮实验窗口 / 判定对象=焦点变化事件",
            )
            "automation.accessibilityWriteCount" -> eventCountValue(
                interactionSnapshot.accessibilityWriteCount,
                "当前无无触摸写入样本",
                sampleCount = interactionSnapshot.inputEventCount,
                detail = "汇总方式=COUNT / 统计窗口=本轮实验窗口 / 判定对象=文本写入事件",
            )

            "touch.lastDownTs" -> timestampValue(
                interactionSnapshot.lastTouchDownTs,
                "当前无触摸样本",
                detail = "汇总方式=LAST / 统计窗口=本轮实验窗口内最近一次有效手势",
            )
            "touch.lastUpTs" -> timestampValue(
                interactionSnapshot.lastTouchUpTs,
                "当前无触摸样本",
                detail = "汇总方式=LAST / 统计窗口=本轮实验窗口内最近一次有效手势",
            )
            "touch.downUpDurationMs" -> longValue(
                interactionSnapshot.downUpDurationMs,
                "当前无完整触摸抬起样本",
                detail = "汇总方式=LAST / 统计窗口=本轮实验窗口内最近一次有效手势",
            )
            "touch.pathPointCount" -> intValue(
                interactionSnapshot.pathPointCount,
                "当前无触摸轨迹样本",
                detail = "汇总方式=LAST / 统计窗口=本轮实验窗口内最近一次有效手势 / 样本数=${interactionSnapshot.touchCount}",
            )
            "touch.pathLength" -> doubleValue(
                interactionSnapshot.pathLength.takeIf { it > 0 },
                "当前无触摸轨迹样本",
                detail = "汇总方式=LAST / 当前返回最近一次手势轨迹长度 / 样本数=${interactionSnapshot.touchCount}",
            )
            "touch.velocitySummary" -> unavailableIfMissing(
                stringValue(interactionSnapshot.velocitySummary),
                "当前无触摸轨迹样本",
                successDetail = "汇总方式=LAST / 当前返回最近一次手势速度摘要 / 样本数=${interactionSnapshot.touchCount}",
            )
            "click.clickTs" -> timestampValue(
                interactionSnapshot.lastClickTs,
                "当前无点击样本",
                detail = "汇总方式=LAST / 统计窗口=本轮实验窗口内最近一次有效点击",
            )
            "click.hasTouchBeforeClick" -> booleanValue(interactionSnapshot.hasTouchBeforeClick)
                .takeIf { interactionSnapshot.lastClickTs != null }
                ?.copy(detail = "汇总方式=LAST / 判定对象=最近一次有效点击 / 判定窗口=点击前短窗口")
                ?: ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前无点击样本")
            "click.touchToClickGapMs" -> longValue(
                interactionSnapshot.touchToClickGapMs,
                "当前无点击因果样本",
                detail = "汇总方式=LAST / 判定对象=最近一次有效点击与最近一次有效触摸",
            )
            "focus.focusChangeBeforeInput" -> eventBooleanValue(
                interactionSnapshot.focusChangeBeforeInput,
                interactionSnapshot.inputAfterFocusGapMs != null,
                "当前无输入样本",
                detail = "汇总方式=LAST / 判定对象=最近一次输入事件",
            )
            "input.inputAfterFocusGapMs" -> longValue(
                interactionSnapshot.inputAfterFocusGapMs,
                "当前无焦点后输入样本",
                detail = "汇总方式=LAST / 判定对象=最近一次输入事件",
            )
            "causality.touchFocusInputClickChainComplete" -> eventBooleanValue(
                interactionSnapshot.touchFocusInputClickChainComplete,
                interactionSnapshot.touchCount > 0 || interactionSnapshot.inputEventCount > 0 || interactionSnapshot.clickCount > 0,
                "当前未触发可判定的因果链样本",
                detail = "汇总方式=ANY / 判定对象=本轮窗口内所有触摸-焦点-输入-点击链",
            )
            "causality.clickWithoutTouch" -> eventBooleanValue(
                interactionSnapshot.clickWithoutTouch,
                interactionSnapshot.lastClickTs != null,
                "当前无点击样本",
                detail = "汇总方式=ANY / 判定对象=本轮窗口内所有点击事件",
            )
            "causality.inputWithoutTouch" -> eventBooleanValue(
                interactionSnapshot.inputWithoutTouch,
                interactionSnapshot.inputAfterFocusGapMs != null || interactionSnapshot.sourceType != null,
                "当前无输入样本",
                detail = "汇总方式=ANY / 判定对象=本轮窗口内所有输入事件",
            )
            "causality.sameCoordClickRate" -> doubleValue(
                interactionSnapshot.sameCoordClickRate,
                "当前无足够点击样本",
                detail = "汇总方式=STATS / 判定对象=本轮窗口内所有有效点击 / 样本数=${interactionSnapshot.clickCount}",
            )
            "causality.repeatedUiPathHash" -> unavailableIfMissing(
                stringValue(interactionSnapshot.repeatedUiPathHash),
                "统计窗口为空",
                successDetail = "汇总方式=STATS / 判定对象=本轮窗口内 UI 路径事件",
            )
            "causality.uiPathStabilitySummary" -> unavailableIfMissing(
                stringValue(interactionSnapshot.uiPathStabilitySummary),
                "统计窗口为空",
                successDetail = "汇总方式=STATS / 判定对象=本轮窗口内 UI 路径事件",
            )

            "input.sourceType" -> inputSourceTypeValue(interactionSnapshot)
            "input.lastSourceType" -> inputLastSourceTypeValue(interactionSnapshot)
            "input.sourceTypeSummary" -> inputSourceSummaryValue(interactionSnapshot)
            "input.keyEventCount" -> eventCountValue(interactionSnapshot.keyEventCount, "当前无按键样本", sampleCount = interactionSnapshot.keyEventCount, detail = "汇总方式=COUNT / 判定对象=KeyEvent / 统计窗口=本轮实验窗口")
            "input.commitTextCount" -> eventCountValue(interactionSnapshot.commitTextCount, "当前无输入样本", sampleCount = interactionSnapshot.inputEventCount, detail = "汇总方式=COUNT / 判定对象=逐字输入事件 / 统计窗口=本轮实验窗口")
            "input.pasteCount" -> eventCountValue(interactionSnapshot.pasteCount, "当前无粘贴样本", sampleCount = interactionSnapshot.inputEventCount, detail = "汇总方式=COUNT / 判定对象=粘贴写入事件 / 统计窗口=本轮实验窗口")
            "input.setTextCount" -> eventCountValue(interactionSnapshot.setTextCount, "当前无程序写入样本", sampleCount = interactionSnapshot.inputEventCount, detail = "汇总方式=COUNT / 判定对象=程序写入事件 / 统计窗口=本轮实验窗口")
            "input.batchInsertCount" -> eventCountValue(interactionSnapshot.batchInsertCount, "当前无批量写入样本", sampleCount = interactionSnapshot.inputEventCount, detail = "汇总方式=COUNT / 判定对象=批量写入事件 / 统计窗口=本轮实验窗口")
            "input.textLengthDelta" -> stringValue(interactionSnapshot.textLengthDelta.toString())
                .takeIf { hasInputEvent(interactionSnapshot) }
                ?.copy(detail = "汇总方式=STATS / 判定对象=文本写入事件 / 统计窗口=本轮实验窗口")
                ?: ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前无输入样本")
            "input.selectionJumpCount" -> ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前版本未跟踪 selection 跳变")
            "input.avgInterKeyGapMs" -> doubleValue(interactionSnapshot.avgInterKeyGapMs, "当前无按键样本", detail = "汇总方式=STATS / 判定对象=KeyEvent 间隔样本 / 样本数=${interactionSnapshot.keyEventCount}")
            "input.minInterKeyGapMs" -> longValue(interactionSnapshot.minInterKeyGapMs, "当前无按键样本", detail = "汇总方式=STATS / 判定对象=KeyEvent 间隔样本 / 样本数=${interactionSnapshot.keyEventCount}")
            "input.maxInterKeyGapMs" -> longValue(interactionSnapshot.maxInterKeyGapMs, "当前无按键样本", detail = "汇总方式=STATS / 判定对象=KeyEvent 间隔样本 / 样本数=${interactionSnapshot.keyEventCount}")
            "input.rhythmVariance" -> doubleValue(interactionSnapshot.rhythmVariance, "当前无足够按键样本", detail = "汇总方式=STATS / 判定对象=KeyEvent 间隔样本 / 样本数=${interactionSnapshot.keyEventCount}")
            "input.fullReplaceWrite" -> eventBooleanValue(
                interactionSnapshot.fullReplaceWrite,
                hasInputEvent(interactionSnapshot),
                "当前无输入样本",
                detail = "汇总方式=ANY / 判定对象=本轮窗口内所有文本写入事件",
            )
            "input.clipboardRelatedWrite" -> eventBooleanValue(
                interactionSnapshot.clipboardRelatedWrite,
                hasInputEvent(interactionSnapshot),
                "当前无输入样本",
                detail = "汇总方式=ANY / 判定对象=本轮窗口内所有文本写入事件 + 剪贴板状态",
            )

            "debug.adbEnabled" -> ResolvedFieldValue(
                FieldValueStatus.VALUE,
                value = (globalIntValue(Settings.Global.ADB_ENABLED) == 1).toString(),
                detail = if (globalIntValue(Settings.Global.ADB_ENABLED) == 1) "检测结果：ADB 已开启" else "检测结果：ADB 未开启",
            )
            "debug.usbConnected" -> booleanValue(isUsbConnected())
            "debug.isDebuggerConnected" -> ResolvedFieldValue(
                FieldValueStatus.VALUE,
                value = Debug.isDebuggerConnected().toString(),
                detail = if (Debug.isDebuggerConnected()) "检测结果：当前存在调试器连接" else "检测结果：当前未连接调试器",
            )
            "debug.devSettingsEnabled" -> booleanValue(globalIntValue("development_settings_enabled") == 1)

            "integrity.root.suExists" -> ResolvedFieldValue(
                FieldValueStatus.VALUE,
                value = suExists().toString(),
                detail = if (suExists()) "检测结果：发现 su 路径" else "检测结果：未发现 su 路径",
            )
            "integrity.root.magiskPathHit" -> ResolvedFieldValue(
                FieldValueStatus.VALUE,
                value = magiskPathHit().toString(),
                detail = if (magiskPathHit()) "检测结果：命中 Magisk 路径" else "检测结果：未命中 Magisk 路径",
            )
            "integrity.hook.xposedPkgHit" -> ResolvedFieldValue(
                FieldValueStatus.VALUE,
                value = xposedPackageHit().toString(),
                detail = if (xposedPackageHit()) "检测结果：命中 Xposed/LSPosed 包" else "检测结果：未命中 Xposed/LSPosed 包",
            )
            "integrity.hook.fridaPkgHit" -> ResolvedFieldValue(
                FieldValueStatus.VALUE,
                value = fridaPackageHit().toString(),
                detail = if (fridaPackageHit()) "检测结果：命中 Frida 相关包" else "检测结果：未命中 Frida 相关包",
            )
            "integrity.hook.mapsSuspiciousSo" -> stringValue(suspiciousMapsSummary())
            "integrity.hook.tracerPid" -> stringValue(tracerPidSummary())
            "integrity.multiOpen.dualAppHit" -> ResolvedFieldValue(
                FieldValueStatus.VALUE,
                value = isCloneLikeEnvironment().toString(),
                detail = if (isCloneLikeEnvironment()) "检测结果：疑似双开/分身环境" else "检测结果：未发现明显双开线索",
            )
            "integrity.virtualization.overlayFsHit" -> ResolvedFieldValue(
                FieldValueStatus.VALUE,
                value = procMountsContains("overlay").toString(),
                detail = if (procMountsContains("overlay")) "检测结果：命中 overlayfs 线索" else "检测结果：未命中 overlayfs 线索",
            )
            "integrity.virtualization.mountRisk" -> stringValue(mountRiskSummary())
            "integrity.virtualization.cgroupRisk" -> stringValue(cgroupRiskSummary())
            "integrity.virtualization.cloudPhonePkgHit" -> booleanValue(cloudPhonePackageHit())
            "integrity.attestation.supported" -> ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前版本未接入完整性证明")
            "integrity.attestation.resultSummary" -> ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前版本未接入完整性证明结果")

            "overlay.systemAlertWindowGranted" -> ResolvedFieldValue(
                FieldValueStatus.VALUE,
                value = Settings.canDrawOverlays(appContext).toString(),
                detail = if (Settings.canDrawOverlays(appContext)) "检测结果：已授予悬浮窗权限" else "检测结果：未授予悬浮窗权限",
            )
            "overlay.hasObscuredTouch" -> eventBooleanValue(
                interactionSnapshot.obscuredTouchFlagHit,
                interactionSnapshot.obscuredTouchCount > 0,
                "当前无被遮挡触摸样本",
                detail = "汇总方式=ANY / 判定对象=Window touch 流 / 统计窗口=本轮实验窗口",
            )
            "overlay.windowObscuredFlagHit" -> eventBooleanValue(
                interactionSnapshot.obscuredTouchFlagHit,
                interactionSnapshot.obscuredTouchCount > 0,
                "当前无被遮挡触摸样本",
                detail = "汇总方式=ANY / 判定对象=Window touch 流 / 统计窗口=本轮实验窗口",
            )
            "overlay.overlayAppSummary" -> stringValue(overlaySummary())
            "window.isSecureWindow" -> booleanValue(
                activityProvider()?.window?.attributes?.flags?.and(android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0,
            )
            "window.hasAccessibilityOverlayHint" -> booleanValue(hasOverlayLikeService())
            "window.mediaProjectionActiveHint" -> ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前版本未接入录屏会话检测")
            "window.screenCaptureRiskHint" -> stringValue(screenCaptureRiskHint())

            "deviceSecurity.hasLockScreen" -> booleanValue(keyguardManager.isKeyguardLocked || keyguardManager.isDeviceSecure)
            "deviceSecurity.isKeyguardSecure" -> booleanValue(keyguardManager.isDeviceSecure)
            "deviceSecurity.biometricEnrolledSummary" -> stringValue(biometricSummary())
            "usage.screenOnDurationMs" -> longValue(screenOnDurationMs(), "当前统计窗口为空")
            "usage.foregroundSessionDurationMs" -> longValue(foregroundSessionDurationMs(interactionSnapshot), "当前统计窗口为空")
            "usage.singleAppDominanceRate" -> ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "需多会话统计")
            "usage.nightActiveRate" -> stringValue(nightActiveRateSummary())
            "usage.longOnlineFlag" -> booleanValue((System.currentTimeMillis() - collectorInitTime) >= 30 * 60 * 1_000L)
            "usage.backgroundWakeupCount" -> ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前版本未跟踪后台唤醒次数")

            else -> ResolvedFieldValue(FieldValueStatus.MISSING, detail = "未知字段")
        }
    }

    private fun clipMimeTypes(): String? {
        val description = clipboardManager.primaryClipDescription ?: return null
        val types = mutableListOf<String>()
        if (description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN)) types += "text/plain"
        if (description.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)) types += "text/html"
        if (description.hasMimeType(ClipDescription.MIMETYPE_TEXT_URILIST)) types += "text/uri-list"
        return types.distinct().joinToString().ifBlank { null }
    }

    private fun clipboardText(): String? {
        val item = clipboardManager.primaryClip?.getItemAt(0) ?: return null
        return item.coerceToText(appContext)?.toString()
    }

    private fun clipboardSummary(): String? {
        val label = clipboardManager.primaryClipDescription?.label?.toString()?.takeIf { it.isNotBlank() }
        val text = clipboardText()
        val summary = mutableListOf<String>()
        summary += if (clipboardManager.hasPrimaryClip()) "有内容" else "无内容"
        if (!text.isNullOrBlank()) summary += "文本长度=${text.length}"
        if (!label.isNullOrBlank()) summary += "标签=$label"
        val mime = clipMimeTypes()
        if (!mime.isNullOrBlank()) summary += mime
        return summary.joinToString(" / ").ifBlank { null }
    }

    private fun packageInfo() = packageManager.getPackageInfo(appContext.packageName, 0)

    private fun ensureRuntimeState() {
        if (!runtimePrefs.getBoolean(KEY_STARTED_ONCE, false)) {
            runtimePrefs.edit()
                .putBoolean(KEY_STARTED_ONCE, true)
                .putInt(KEY_START_COUNT, 1)
                .putLong(KEY_BOOT_MARKER, currentBootMarker)
                .putInt(KEY_BOOT_COUNT, 1)
                .apply()
        } else {
            val lastBootMarker = runtimePrefs.getLong(KEY_BOOT_MARKER, -1L)
            val startCount = runtimePrefs.getInt(KEY_START_COUNT, 0) + 1
            val bootCount = runtimePrefs.getInt(KEY_BOOT_COUNT, 1) +
                if (lastBootMarker <= 0L || kotlin.math.abs(lastBootMarker - currentBootMarker) > 60_000L) 1 else 0
            runtimePrefs.edit()
                .putInt(KEY_START_COUNT, startCount)
                .putInt(KEY_BOOT_COUNT, bootCount)
                .putLong(KEY_BOOT_MARKER, currentBootMarker)
                .apply()
        }
        if (runtimePrefs.getString(KEY_LOCAL_ID, null) == null) {
            runtimePrefs.edit().putString(KEY_LOCAL_ID, UUID.randomUUID().toString()).apply()
        }
    }

    private fun androidIdValue(): ResolvedFieldValue {
        val id = Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID)
        return when {
            id.isNullOrBlank() -> ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "系统未返回 Android ID")
            else -> ResolvedFieldValue(FieldValueStatus.VALUE, value = id)
        }
    }

    @Suppress("DEPRECATION")
    private fun deviceIdValue(): ResolvedFieldValue {
        if (!hasPermission(Manifest.permission.READ_PHONE_STATE)) {
            return ResolvedFieldValue(FieldValueStatus.PERMISSION_REQUIRED, detail = "READ_PHONE_STATE")
        }
        val value = runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && telephonyManager.imei != null -> telephonyManager.imei
                else -> telephonyManager.deviceId
            }
        }.getOrNull()
        return when {
            value.isNullOrBlank() -> ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前设备未返回 Telephony deviceId")
            else -> ResolvedFieldValue(FieldValueStatus.VALUE, value = value)
        }
    }

    private fun localIdValue(): ResolvedFieldValue {
        val value = runtimePrefs.getString(KEY_LOCAL_ID, null)
        return if (value.isNullOrBlank()) {
            ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "本地 ID 初始化失败")
        } else {
            ResolvedFieldValue(FieldValueStatus.VALUE, value = value)
        }
    }

    private fun drmIdValue(): ResolvedFieldValue {
        return runCatching {
            val mediaDrm = MediaDrm(WIDEVINE_UUID)
            try {
                val bytes = mediaDrm.getPropertyByteArray(MediaDrm.PROPERTY_DEVICE_UNIQUE_ID)
                bytes.joinToString("") { "%02x".format(it) }
            } finally {
                mediaDrm.release()
            }
        }.fold(
            onSuccess = { value ->
                if (value.isBlank()) ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "DRM 唯一标识为空")
                else ResolvedFieldValue(FieldValueStatus.VALUE, value = value)
            },
            onFailure = {
                ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前设备或系统不支持 DRM ID")
            },
        )
    }

    private fun ipSample(): String? {
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { address -> !address.isLoopbackAddress && address is Inet4Address }
                ?.hostAddress
        }.getOrNull()
    }

    private fun activeSourceIp(): String? = ipSample()

    private fun networkCardType(): String? = networkTransportSummary()

    private fun oneIpInfo(): String? {
        val ip = activeSourceIp() ?: return null
        return "activeIp=$ip / ${networkTransportSummary()}"
    }

    private fun interfaceIpv4Address(name: String): String? {
        return runCatching {
            NetworkInterface.getByName(name)?.inetAddresses?.toList()
                ?.firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
                ?.hostAddress
        }.getOrNull()
    }

    private fun localIpList(): String? {
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp }
                .flatMap { iface ->
                    iface.inetAddresses.toList()
                        .filter { address -> !address.isLoopbackAddress && address is Inet4Address }
                        .map { "${iface.name}=${it.hostAddress}" }
                }
                .joinToString(" / ")
                .ifBlank { null }
        }.getOrNull()
    }

    private fun networkLinkSummary(interfaceName: String): ResolvedFieldValue {
        val networkInterface = runCatching { NetworkInterface.getByName(interfaceName) }.getOrNull()
            ?: return ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "$interfaceName 不存在")
        val value = buildString {
            append("name=${networkInterface.name}")
            append(" / up=${networkInterface.isUp}")
            append(" / mtu=${networkInterface.mtu}")
            append(" / ip=${interfaceIpv4Address(interfaceName) ?: "none"}")
        }
        return ResolvedFieldValue(FieldValueStatus.VALUE, value = value)
    }

    private fun linkPropertiesDnsCount(): String? {
        val linkProperties = connectivityManager.getLinkProperties(connectivityManager.activeNetwork) ?: return null
        return linkProperties.dnsServers.size.toString()
    }

    private fun linkPropertiesRouteCount(): String? {
        val linkProperties = connectivityManager.getLinkProperties(connectivityManager.activeNetwork) ?: return null
        return linkProperties.routes.size.toString()
    }

    private fun hasProxyConfigured(): Boolean {
        val proxyInfo = connectivityManager.defaultProxy
        return proxyInfo != null && !proxyInfo.host.isNullOrBlank()
    }

    private fun proxySummary(): String {
        val proxyInfo = connectivityManager.defaultProxy
        return if (proxyInfo == null || proxyInfo.host.isNullOrBlank()) {
            "未发现代理"
        } else {
            "host=${proxyInfo.host} / port=${proxyInfo.port}"
        }
    }

    private fun wifiRxBytes(): Long {
        val total = TrafficStats.getTotalRxBytes()
        val mobile = TrafficStats.getMobileRxBytes()
        return if (total >= 0L && mobile >= 0L) (total - mobile).coerceAtLeast(0L) else -1L
    }

    private fun wifiTxBytes(): Long {
        val total = TrafficStats.getTotalTxBytes()
        val mobile = TrafficStats.getMobileTxBytes()
        return if (total >= 0L && mobile >= 0L) (total - mobile).coerceAtLeast(0L) else -1L
    }

    private fun trafficBytesValue(value: Long): ResolvedFieldValue {
        return if (value < 0L) {
            ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "系统未提供网络流量统计")
        } else {
            ResolvedFieldValue(FieldValueStatus.VALUE, value = value.toString())
        }
    }

    private fun networkTransportSummary(): String {
        val capabilities = connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
        if (capabilities == null) return "无活动网络"
        return buildList {
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add("Wi‑Fi")
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add("Cellular")
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add("Ethernet")
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) add("VPN")
        }.joinToString(" / ").ifBlank { "Other" }
    }

    private fun simStateSummary(): String {
        return when (telephonyManager.simState) {
            TelephonyManager.SIM_STATE_ABSENT -> "ABSENT"
            TelephonyManager.SIM_STATE_NETWORK_LOCKED -> "NETWORK_LOCKED"
            TelephonyManager.SIM_STATE_PIN_REQUIRED -> "PIN_REQUIRED"
            TelephonyManager.SIM_STATE_PUK_REQUIRED -> "PUK_REQUIRED"
            TelephonyManager.SIM_STATE_READY -> "READY"
            else -> "UNKNOWN"
        }
    }

    private fun orientationSummary(orientation: Int): String {
        return when (orientation) {
            Configuration.ORIENTATION_LANDSCAPE -> "横屏"
            Configuration.ORIENTATION_PORTRAIT -> "竖屏"
            else -> "未知"
        }
    }

    private fun rotationSummary(rotation: Int?): String? {
        return when (rotation) {
            Surface.ROTATION_0 -> "0"
            Surface.ROTATION_90 -> "90"
            Surface.ROTATION_180 -> "180"
            Surface.ROTATION_270 -> "270"
            else -> null
        }
    }

    private fun offsetSummary(): String {
        val timeZone = TimeZone.getDefault()
        val offsetMillis = timeZone.getOffset(System.currentTimeMillis())
        val totalMinutes = offsetMillis / 60_000
        val hours = totalMinutes / 60
        val minutes = kotlin.math.abs(totalMinutes % 60)
        val sign = if (totalMinutes >= 0) "+" else "-"
        return "UTC$sign${kotlin.math.abs(hours).toString().padStart(2, '0')}:${minutes.toString().padStart(2, '0')} / ${timeZone.displayName}"
    }

    private fun calendarSummary(): String {
        val calendar = Calendar.getInstance()
        return "${calendar.get(Calendar.YEAR)}-${calendar.get(Calendar.MONTH) + 1}-${calendar.get(Calendar.DAY_OF_MONTH)} / week=${calendar.get(Calendar.WEEK_OF_YEAR)} / weekday=${calendar.get(Calendar.DAY_OF_WEEK)} / ${calendar.timeZone.id}"
    }

    private fun appTaskStateSummary(): String {
        val running = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(running)
        val importanceSummary = when (running.importance) {
            ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND -> "前台"
            ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE -> "可见"
            ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE -> "服务"
            ActivityManager.RunningAppProcessInfo.IMPORTANCE_BACKGROUND -> "后台"
            else -> "importance=${running.importance}"
        }
        val taskId = activityProvider()?.taskId?.toString() ?: "unknown"
        return "taskId=$taskId / process=$importanceSummary / foreground=${isForegroundProvider()}"
    }

    private fun selectionSummary(activity: Activity?): String? {
        val textView = activity?.currentFocus as? TextView ?: return null
        val start = textView.selectionStart
        val end = textView.selectionEnd
        return if (start >= 0 && end >= 0) "$start..$end" else null
    }

    private fun currentFocusText(activity: Activity?): String? {
        return (activity?.currentFocus as? TextView)?.text?.toString()
    }

    private fun clipboardRelationSummary(spec: ExperimentSpec): String? {
        val inputText = spec.context.inputText.takeIf { it.isNotBlank() } ?: currentFocusText(activityProvider())
        val clipboardText = clipboardText()
        return when {
            inputText.isNullOrBlank() && clipboardText.isNullOrBlank() -> null
            inputText == clipboardText -> "与剪贴板文本一致"
            !inputText.isNullOrBlank() && !clipboardText.isNullOrBlank() -> "输入长度=${inputText.length} / 剪贴板长度=${clipboardText.length}"
            else -> "可见信息不足，无法判断"
        }
    }

    private fun hasSensor(type: Int): Boolean = sensorManager.getDefaultSensor(type) != null

    private fun inputDeviceSummary(): String? {
        return runCatching {
            InputDevice.getDeviceIds()
                .take(6)
                .mapNotNull { id -> InputDevice.getDevice(id)?.name }
                .joinToString(" / ")
                .ifBlank { null }
        }.getOrNull()
    }

    private fun batteryIntent(): Intent? =
        appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

    private fun batteryLevel(): Int? {
        val intent = batteryIntent() ?: return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        return (level * 100f / scale).toInt()
    }

    private fun batteryStatusSummary(): String? {
        return when (batteryIntent()?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "充电中"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "放电中"
            BatteryManager.BATTERY_STATUS_FULL -> "已充满"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "未充电"
            else -> null
        }
    }

    private fun isCharging(): Boolean {
        val status = batteryIntent()?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun batteryTemperatureSummary(): String? {
        val temp = batteryIntent()?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: return null
        if (temp < 0) return null
        return "${temp / 10f}°C"
    }

    private fun batteryHealthSummary(): String? {
        return when (batteryIntent()?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
            BatteryManager.BATTERY_HEALTH_COLD -> "过冷"
            BatteryManager.BATTERY_HEALTH_DEAD -> "损坏"
            BatteryManager.BATTERY_HEALTH_GOOD -> "良好"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "过热"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "过压"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "未知故障"
            else -> null
        }
    }

    private fun memoryInfo(): ActivityManager.MemoryInfo {
        return ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)
    }

    private fun storageSummary(path: String): Pair<String, String> {
        val statFs = StatFs(path)
        return formatBytes(statFs.availableBytes) to formatBytes(statFs.totalBytes)
    }

    private fun cameraCountSummary(): String? {
        val count = listOf(
            PackageManager.FEATURE_CAMERA,
            PackageManager.FEATURE_CAMERA_FRONT,
        ).count { packageManager.hasSystemFeature(it) }
        return count.toString()
    }

    private fun enabledAccessibilityServices(): List<AccessibilityServiceInfo> {
        return accessibilityManager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
    }

    private fun installedAccessibilityServices(): List<AccessibilityServiceInfo> {
        return accessibilityManager.installedAccessibilityServiceList ?: emptyList()
    }

    private fun enabledAccessibilityServicePackages(): String? {
        return enabledAccessibilityServices()
            .map { it.resolveInfo.serviceInfo.packageName }
            .distinct()
            .joinToString(" / ")
            .ifBlank { null }
    }

    private fun hasGestureCapableService(): Boolean {
        return enabledAccessibilityServices().any { info ->
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                info.capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES != 0
        }
    }

    private fun hasOverlayLikeService(): Boolean {
        return enabledAccessibilityServices().any { info ->
            info.flags and AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS != 0 ||
                info.canRetrieveWindowContent
        }
    }

    private fun enabledAccessibilityServicesSummary(): String? {
        val services = enabledAccessibilityServices()
        if (services.isEmpty()) return "无已启用服务"
        return services.take(6).joinToString(" / ") { info ->
            val label = runCatching { info.resolveInfo.serviceInfo.loadLabel(packageManager).toString() }.getOrNull()
            label ?: info.resolveInfo.serviceInfo.packageName
        }
    }

    private fun overlaySummary(): String {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(appContext) else true
        return "悬浮窗权限=${if (granted) "已授权" else "未授权"} / Android=${Build.VERSION.SDK_INT}"
    }

    private fun screenReaderLikelySummary(): String {
        val services = enabledAccessibilityServices()
        val serviceNames = services.joinToString(" ") {
            "${it.resolveInfo.serviceInfo.packageName} ${runCatching { it.resolveInfo.serviceInfo.loadLabel(packageManager).toString() }.getOrNull().orEmpty()}"
        }.lowercase(Locale.US)
        return when {
            accessibilityManager.isTouchExplorationEnabled -> "可能存在屏幕朗读/辅助朗读"
            "talkback" in serviceNames -> "检测到 TalkBack 相关服务"
            services.isNotEmpty() -> "存在辅助功能服务，但未明显识别为朗读"
            else -> "未发现明显屏幕朗读线索"
        }
    }

    private fun controlRiskSummary(): String {
        val flags = buildList {
            if (accessibilityManager.isEnabled) add("辅助功能开启")
            if (enabledAccessibilityServices().isNotEmpty()) add("存在辅助功能服务")
            if (accessibilityManager.isTouchExplorationEnabled) add("触摸探索开启")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.canDrawOverlays(appContext)) add("悬浮窗权限已授权")
            if (globalIntValue(Settings.Global.ADB_ENABLED) == 1) add("ADB 已开启")
            if (globalIntValue("show_touches") == 1) add("显示触摸操作开启")
            if (systemIntValue("pointer_location") == 1) add("指针位置开启")
        }
        return if (flags.isEmpty()) "未发现明显自动化控制线索" else flags.joinToString(" / ")
    }

    private fun safeStatusSummary(): String {
        val risks = mutableListOf<String>()
        if (isRootLikely()) risks += "root"
        if (hasXposedSignals()) risks += "xposed"
        if (hasFridaSignals()) risks += "frida"
        if (isEmulatorLikely()) risks += "simulator"
        if (hasProxyConfigured()) risks += "proxy"
        if (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) risks += "debug"
        return if (risks.isEmpty()) "safe" else "risk:${risks.joinToString(",")}"
    }

    private fun isRootLikely(): Boolean {
        val testKeys = Build.TAGS?.contains("test-keys") == true
        return testKeys || suExists()
    }

    private fun suExists(): Boolean {
        return listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/system/app/Superuser.apk",
            "/system/bin/.ext/su",
            "/system/usr/we-need-root/su-backup",
        ).any { File(it).exists() }
    }

    private fun magiskPathHit(): Boolean {
        return listOf(
            "/sbin/.magisk",
            "/data/adb/magisk",
            "/cache/.disable_magisk",
        ).any { File(it).exists() }
    }

    private fun hasXposedSignals(): Boolean {
        val mapHit = procMapsContains("xposed", "lsposed", "edxp")
        val classHit = runCatching { Class.forName("de.robv.android.xposed.XposedBridge") }.isSuccess
        return mapHit || classHit
    }

    private fun hasFridaSignals(): Boolean {
        return procMapsContains("frida", "gum-js-loop", "gadget")
    }

    private fun suspiciousMapsSummary(): String {
        return when {
            procMapsContains("frida", "gum-js-loop", "gadget") -> "frida"
            procMapsContains("xposed", "lsposed", "edxp") -> "xposed"
            else -> "未发现可疑 so"
        }
    }

    private fun tracerPidSummary(): String {
        return runCatching {
            File("/proc/self/status").readLines()
                .firstOrNull { it.startsWith("TracerPid:") }
                ?.substringAfter(':')
                ?.trim()
        }.getOrNull() ?: "unknown"
    }

    private fun xposedPackageHit(): Boolean {
        val candidates = listOf(
            "org.lsposed.manager",
            "de.robv.android.xposed.installer",
            "me.weishu.exp",
        )
        return candidates.any(::isPackageInstalled)
    }

    private fun fridaPackageHit(): Boolean {
        val candidates = listOf(
            "re.frida.server",
            "com.frida.helper",
        )
        return candidates.any(::isPackageInstalled)
    }

    private fun hookSummary(): String {
        val signals = buildList {
            if (hasXposedSignals()) add("xposed")
            if (hasFridaSignals()) add("frida")
        }
        return if (signals.isEmpty()) "未发现明显 Hook 线索" else "疑似 Hook: ${signals.joinToString(",")}"
    }

    private fun isEmulatorLikely(): Boolean {
        val props = listOf(
            Build.FINGERPRINT,
            Build.MODEL,
            Build.PRODUCT,
            Build.HARDWARE,
            Build.MANUFACTURER,
            Build.BRAND,
            Build.DEVICE,
        ).joinToString(" ").lowercase(Locale.US)
        val emulatorTokens = listOf("generic", "emulator", "sdk", "goldfish", "ranchu", "vbox", "simulator")
        return emulatorTokens.any { it in props }
    }

    private fun isCloneLikeEnvironment(): Boolean {
        val filesPath = appContext.filesDir.absolutePath.lowercase(Locale.US)
        val packagePath = appContext.packageCodePath.lowercase(Locale.US)
        val cloneTokens = listOf("parallel", "dual", "clone", "virtual", "container")
        return cloneTokens.any { it in filesPath || it in packagePath }
    }

    private fun networkStrategySummary(): String {
        return "${networkTransportSummary()} / metered=${connectivityManager.isActiveNetworkMetered} / proxy=${hasProxyConfigured()}"
    }

    private fun asyncStatusSummary(spec: ExperimentSpec): String {
        return when {
            spec.trigger.repeatCount > 1 -> "重复执行 x${spec.trigger.repeatCount}"
            spec.trigger.delaySeconds > 0 -> "延迟 ${spec.trigger.delaySeconds}s 执行"
            else -> "即时执行"
        }
    }

    private fun internalUsedStorageSummary(): String {
        val statFs = StatFs(appContext.filesDir.absolutePath)
        val usedBytes = (statFs.totalBytes - statFs.availableBytes).coerceAtLeast(0L)
        return formatBytes(usedBytes)
    }

    private fun mountRiskSummary(): String {
        val flags = buildList {
            if (procMountsContains("overlay")) add("overlayfs")
            if (procMountsContains("virtual", "container")) add("container")
        }
        return if (flags.isEmpty()) "未发现明显挂载风险" else flags.joinToString(" / ")
    }

    private fun cgroupRiskSummary(): String {
        val groups = runCatching { File("/proc/self/cgroup").readText().lowercase(Locale.US) }.getOrDefault("")
        return when {
            groups.isBlank() -> "无 cgroup 信息"
            listOf("docker", "kubepods", "lxc", "container").any { it in groups } -> "疑似容器化 cgroup"
            else -> "未发现明显 cgroup 风险"
        }
    }

    private fun procMountsContains(vararg tokens: String): Boolean {
        return runCatching {
            val content = File("/proc/mounts").takeIf { it.canRead() }?.readText()?.lowercase(Locale.US) ?: return@runCatching false
            tokens.any { it.lowercase(Locale.US) in content }
        }.getOrDefault(false)
    }

    private fun cloudPhonePackageHit(): Boolean {
        val candidates = listOf(
            "com.redfinger.app",
            "com.netease.mumu.cloud",
            "com.vmos.pro",
        )
        return candidates.any(::isPackageInstalled)
    }

    private fun isUsbConnected(): Boolean {
        val plugged = batteryIntent()?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: return false
        return plugged == BatteryManager.BATTERY_PLUGGED_USB
    }

    private fun volumeSummary(): String {
        return "music=${audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)}/${audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)}"
    }

    private fun screenCaptureRiskHint(): String {
        val secure = activityProvider()?.window?.attributes?.flags?.and(android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0
        return if (secure) {
            "FLAG_SECURE 已开启，录屏风险较低"
        } else {
            "未开启 FLAG_SECURE，无法排除录屏/投屏"
        }
    }

    private fun biometricSummary(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return "系统版本较低，未统一提供生物识别状态"
        }
        val biometricManager = appContext.getSystemService(android.hardware.biometrics.BiometricManager::class.java)
            ?: return "系统未提供 BiometricManager"
        val result = biometricManager.canAuthenticate()
        return when (result) {
            android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS -> "已配置"
            android.hardware.biometrics.BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "未录入"
            android.hardware.biometrics.BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> "无硬件"
            android.hardware.biometrics.BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "硬件不可用"
            else -> "状态=$result"
        }
    }

    private fun screenOnDurationMs(): Long? {
        return if (powerManager.isInteractive) {
            System.currentTimeMillis() - collectorInitTime
        } else {
            0L
        }
    }

    private fun foregroundSessionDurationMs(snapshot: InteractionSnapshot): Long? {
        return if (isForegroundProvider()) {
            System.currentTimeMillis() - snapshot.windowStartedAtMs
        } else {
            0L
        }
    }

    private fun nightActiveRateSummary(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (hour in 0..6 || hour >= 23) "当前处于夜间活跃窗口" else "当前不在夜间活跃窗口"
    }

    private fun isPackageInstalled(packageName: String): Boolean {
        return runCatching {
            packageManager.getPackageInfo(packageName, 0)
            true
        }.getOrDefault(false)
    }

    private fun weaponStatusSummary(): String {
        val flags = buildList {
            if (isRootLikely()) add("root")
            if (hasXposedSignals() || hasFridaSignals()) add("hook")
            if (isEmulatorLikely()) add("simulator")
            if (hasProxyConfigured()) add("proxy")
            if (keyguardManager.isDeviceSecure) add("hasPassword")
            if (telephonyManager.simState == TelephonyManager.SIM_STATE_ABSENT) add("sim_absent")
        }
        return if (flags.isEmpty()) "normal" else flags.joinToString(" / ")
    }

    private fun weaponRiskSummary(): String {
        val score = listOf(
            isRootLikely(),
            hasXposedSignals(),
            hasFridaSignals(),
            isEmulatorLikely(),
            hasProxyConfigured(),
            (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0,
        ).count { it }
        return when {
            score >= 4 -> "high"
            score >= 2 -> "medium"
            else -> "low"
        }
    }

    private fun procMapsContains(vararg tokens: String): Boolean {
        return runCatching {
            val content = File("/proc/self/maps").takeIf { it.canRead() }?.readText()?.lowercase(Locale.US) ?: return@runCatching false
            tokens.any { it.lowercase(Locale.US) in content }
        }.getOrDefault(false)
    }

    private fun settingInt(name: String): String? {
        return runCatching {
            Settings.System.getInt(appContext.contentResolver, name).toString()
        }.getOrNull()
    }

    private fun globalFloat(name: String): String? {
        return runCatching {
            Settings.Global.getFloat(appContext.contentResolver, name).toString()
        }.getOrNull()
    }

    private fun globalInt(name: String): String? {
        return runCatching {
            val value = Settings.Global.getInt(appContext.contentResolver, name)
            if (value == 1) "开启" else "关闭"
        }.getOrNull()
    }

    private fun globalIntValue(name: String): Int? {
        return runCatching {
            Settings.Global.getInt(appContext.contentResolver, name)
        }.getOrNull()
    }

    private fun systemIntValue(name: String): Int? {
        return runCatching {
            Settings.System.getInt(appContext.contentResolver, name)
        }.getOrNull()
    }

    private fun hasPermission(permission: String): Boolean {
        return permissionsProvider().any { it.permission == permission && it.granted } ||
            ContextCompat.checkSelfPermission(appContext, permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun FieldDescriptor.toResult(
        status: FieldValueStatus,
        value: String? = null,
        detail: String? = null,
    ): FieldResult {
        return FieldResult(
            key = key,
            displayName = displayName,
            categoryId = categoryId,
            categoryTitle = categoryTitle,
            status = status,
            value = value,
            detail = detail,
            valueType = valueType,
        )
    }

    private fun stringValue(value: String?): ResolvedFieldValue {
        return when {
            value == null -> ResolvedFieldValue(FieldValueStatus.MISSING)
            value.isEmpty() -> ResolvedFieldValue(FieldValueStatus.EMPTY, value = "empty")
            else -> ResolvedFieldValue(FieldValueStatus.VALUE, value = value)
        }
    }

    private fun longValue(value: Long?, missingDetail: String, detail: String? = null): ResolvedFieldValue {
        return value?.let { ResolvedFieldValue(FieldValueStatus.VALUE, value = it.toString(), detail = detail) }
            ?: ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = missingDetail)
    }

    private fun intValue(value: Int, missingDetail: String, detail: String? = null): ResolvedFieldValue {
        return if (value > 0) {
            ResolvedFieldValue(FieldValueStatus.VALUE, value = value.toString(), detail = detail)
        } else {
            ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = missingDetail)
        }
    }

    private fun doubleValue(value: Double?, missingDetail: String, detail: String? = null): ResolvedFieldValue {
        return value?.let { ResolvedFieldValue(FieldValueStatus.VALUE, value = "%.2f".format(Locale.US, it), detail = detail) }
            ?: ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = missingDetail)
    }

    private fun timestampValue(value: Long?, missingDetail: String, detail: String? = null): ResolvedFieldValue {
        return value?.let { ResolvedFieldValue(FieldValueStatus.VALUE, value = formatTime(it), detail = detail) }
            ?: ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = missingDetail)
    }

    private fun eventCountValue(
        value: Int,
        missingDetail: String,
        sampleCount: Int? = null,
        detail: String? = null,
    ): ResolvedFieldValue {
        return if (value > 0) {
            val mergedDetail = buildList {
                detail?.let(::add)
                sampleCount?.let { add("样本数=$it") }
            }.joinToString(" / ").ifBlank { null }
            ResolvedFieldValue(FieldValueStatus.VALUE, value = value.toString(), detail = mergedDetail)
        } else {
            ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = missingDetail)
        }
    }

    private fun eventBooleanValue(
        value: Boolean,
        hasSample: Boolean,
        missingDetail: String,
        detail: String? = null,
    ): ResolvedFieldValue {
        return if (hasSample) {
            ResolvedFieldValue(FieldValueStatus.VALUE, value = value.toString(), detail = detail)
        } else {
            ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = missingDetail)
        }
    }

    private fun inputSourceTypeValue(snapshot: InteractionSnapshot): ResolvedFieldValue {
        if (!hasInputEvent(snapshot)) {
            return ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前无事件样本")
        }
        val source = when {
            snapshot.accessibilityWriteCount > 0 && accessibilityManager.isEnabled -> "accessibility_write"
            snapshot.lastSourceType != null -> snapshot.lastSourceType
            else -> "unknown"
        }
        return ResolvedFieldValue(
            FieldValueStatus.VALUE,
            value = source,
            detail = "汇总方式=LAST / 判定对象=最近一次输入事件 / 统计窗口=本轮实验窗口内最近一次输入事件",
        )
    }

    private fun inputLastSourceTypeValue(snapshot: InteractionSnapshot): ResolvedFieldValue {
        return inputSourceTypeValue(snapshot)
    }

    private fun inputSourceSummaryValue(snapshot: InteractionSnapshot): ResolvedFieldValue {
        if (!hasInputEvent(snapshot)) {
            return ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "当前无事件样本")
        }
        return snapshot.sourceTypeSummary?.let {
            ResolvedFieldValue(
                FieldValueStatus.VALUE,
                value = it,
                detail = "汇总方式=STATS / 判定对象=本轮窗口内所有输入事件 / 统计窗口=本轮实验窗口",
            )
        } ?: ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = "统计窗口为空")
    }

    private fun hasInputEvent(snapshot: InteractionSnapshot): Boolean {
        return snapshot.commitTextCount > 0 ||
            snapshot.pasteCount > 0 ||
            snapshot.setTextCount > 0 ||
            snapshot.batchInsertCount > 0 ||
            snapshot.accessibilityWriteCount > 0
    }

    private fun unavailableIfMissing(value: ResolvedFieldValue, missingDetail: String, successDetail: String? = null): ResolvedFieldValue {
        return if (value.status == FieldValueStatus.VALUE || value.status == FieldValueStatus.EMPTY) {
            if (successDetail != null) value.copy(detail = successDetail) else value
        } else {
            ResolvedFieldValue(FieldValueStatus.UNAVAILABLE, detail = missingDetail)
        }
    }

    private fun booleanValue(value: Boolean): ResolvedFieldValue {
        return ResolvedFieldValue(FieldValueStatus.VALUE, value = value.toString())
    }

    private fun formatDuration(durationMillis: Long): String {
        val minutes = durationMillis / 60_000
        val seconds = (durationMillis % 60_000) / 1_000
        return "${minutes}m ${seconds}s"
    }

    private fun formatTime(timestamp: Long): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestamp))
    }

    private fun formatBytes(bytes: Long): String {
        val units = listOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIndex = 0
        while (value >= 1024 && unitIndex < units.lastIndex) {
            value /= 1024
            unitIndex++
        }
        return String.format(Locale.US, "%.1f %s", value, units[unitIndex])
    }

    private fun buildInteractionDebugTrace(
        spec: ExperimentSpec,
        interactionSnapshot: InteractionSnapshot,
        pageSessionSnapshot: PageSessionSnapshot,
        fieldResults: List<FieldResult>,
    ): InteractionDebugTrace {
        val keys = listOf(
            "click.clickTs",
            "click.hasTouchBeforeClick",
            "click.touchToClickGapMs",
            "causality.clickWithoutTouch",
            "touch.lastDownTs",
            "touch.lastUpTs",
            "touch.downUpDurationMs",
            "touch.pathPointCount",
            "touch.pathLength",
            "touch.velocitySummary",
            "input.lastSourceType",
            "input.sourceTypeSummary",
            "input.keyEventCount",
            "input.commitTextCount",
            "input.pasteCount",
            "input.setTextCount",
            "input.batchInsertCount",
            "input.textLengthDelta",
            "input.fullReplaceWrite",
            "input.clipboardRelatedWrite",
            "causality.inputWithoutTouch",
            "causality.touchFocusInputClickChainComplete",
            "focus.focusChangeBeforeInput",
            "input.inputAfterFocusGapMs",
            "causality.sameCoordClickRate",
            "causality.uiPathStabilitySummary",
            "automation.accessibilityActionCount",
            "automation.accessibilityFocusJumpCount",
            "automation.accessibilityWriteCount",
        )
        val selected = spec.selectedFieldKeys.toSet()
        val resultMap = fieldResults.associateBy { it.key }

        fun resultLayerValue(key: String): String {
            if (key !in selected) return "未纳入本轮字段配置"
            val field = resultMap[key] ?: return "结果对象缺失"
            return buildString {
                append(field.status)
                field.value?.let { append(" / value=$it") }
                field.detail?.let { append(" / detail=$it") }
            }
        }

        return InteractionDebugTrace(
            recorderCounters = linkedMapOf(
                "touchCount" to interactionSnapshot.touchCount.toString(),
                "clickCount" to interactionSnapshot.clickCount.toString(),
                "inputEventCount" to interactionSnapshot.inputEventCount.toString(),
                "keyEventCount" to interactionSnapshot.keyEventCount.toString(),
                "pasteCount" to interactionSnapshot.pasteCount.toString(),
                "setTextCount" to interactionSnapshot.setTextCount.toString(),
                "batchInsertCount" to interactionSnapshot.batchInsertCount.toString(),
                "accessibilityActionCount" to interactionSnapshot.accessibilityActionCount.toString(),
                "accessibilityFocusJumpCount" to interactionSnapshot.accessibilityFocusJumpCount.toString(),
                "accessibilityWriteCount" to interactionSnapshot.accessibilityWriteCount.toString(),
                "activeZone" to (pageSessionSnapshot.activeZone ?: "暂无"),
                "sceneTags" to pageSessionSnapshot.sceneTags.joinToString().ifBlank { "暂无" },
            ),
            snapshotValues = linkedMapOf(
                "click.clickTs" to (interactionSnapshot.lastClickTs?.let(::formatTime) ?: "无值"),
                "click.hasTouchBeforeClick" to interactionSnapshot.hasTouchBeforeClick.toString(),
                "click.touchToClickGapMs" to (interactionSnapshot.touchToClickGapMs?.toString() ?: "无值"),
                "causality.clickWithoutTouch" to interactionSnapshot.clickWithoutTouch.toString(),
                "touch.lastDownTs" to (interactionSnapshot.lastTouchDownTs?.let(::formatTime) ?: "无值"),
                "touch.lastUpTs" to (interactionSnapshot.lastTouchUpTs?.let(::formatTime) ?: "无值"),
                "touch.downUpDurationMs" to (interactionSnapshot.downUpDurationMs?.toString() ?: "无值"),
                "touch.pathPointCount" to interactionSnapshot.pathPointCount.toString(),
                "touch.pathLength" to interactionSnapshot.pathLength.toString(),
                "touch.velocitySummary" to (interactionSnapshot.velocitySummary ?: "无值"),
                "input.lastSourceType" to (interactionSnapshot.lastSourceType ?: "无值"),
                "input.sourceTypeSummary" to (interactionSnapshot.sourceTypeSummary ?: "无值"),
                "input.keyEventCount" to interactionSnapshot.keyEventCount.toString(),
                "input.commitTextCount" to interactionSnapshot.commitTextCount.toString(),
                "input.pasteCount" to interactionSnapshot.pasteCount.toString(),
                "input.setTextCount" to interactionSnapshot.setTextCount.toString(),
                "input.batchInsertCount" to interactionSnapshot.batchInsertCount.toString(),
                "input.textLengthDelta" to interactionSnapshot.textLengthDelta.toString(),
                "input.fullReplaceWrite" to interactionSnapshot.fullReplaceWrite.toString(),
                "input.clipboardRelatedWrite" to interactionSnapshot.clipboardRelatedWrite.toString(),
                "causality.inputWithoutTouch" to interactionSnapshot.inputWithoutTouch.toString(),
                "causality.touchFocusInputClickChainComplete" to interactionSnapshot.touchFocusInputClickChainComplete.toString(),
                "focus.focusChangeBeforeInput" to interactionSnapshot.focusChangeBeforeInput.toString(),
                "input.inputAfterFocusGapMs" to (interactionSnapshot.inputAfterFocusGapMs?.toString() ?: "无值"),
                "causality.sameCoordClickRate" to (interactionSnapshot.sameCoordClickRate?.toString() ?: "无值"),
                "causality.uiPathStabilitySummary" to (interactionSnapshot.uiPathStabilitySummary ?: "无值"),
                "automation.accessibilityActionCount" to interactionSnapshot.accessibilityActionCount.toString(),
                "automation.accessibilityFocusJumpCount" to interactionSnapshot.accessibilityFocusJumpCount.toString(),
                "automation.accessibilityWriteCount" to interactionSnapshot.accessibilityWriteCount.toString(),
            ),
            resultValues = keys.associateWith(::resultLayerValue),
            payloadValues = keys.associateWith(::resultLayerValue),
        )
    }

    private data class ResolvedFieldValue(
        val status: FieldValueStatus,
        val value: String? = null,
        val detail: String? = null,
    )
}
