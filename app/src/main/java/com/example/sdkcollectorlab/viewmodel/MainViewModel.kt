package com.example.sdkcollectorlab.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.sdkcollectorlab.data.ActionTypes
import com.example.sdkcollectorlab.data.AppPage
import com.example.sdkcollectorlab.data.ContextSpec
import com.example.sdkcollectorlab.data.ExperimentLabStore
import com.example.sdkcollectorlab.data.ExperimentPreset
import com.example.sdkcollectorlab.data.ExperimentResult
import com.example.sdkcollectorlab.data.ExperimentSpec
import com.example.sdkcollectorlab.data.ExportFormat
import com.example.sdkcollectorlab.data.ExportRecord
import com.example.sdkcollectorlab.data.ExportStatus
import com.example.sdkcollectorlab.data.NetworkStatus
import com.example.sdkcollectorlab.data.PermissionStatus
import com.example.sdkcollectorlab.data.SdkInitState
import com.example.sdkcollectorlab.data.SdkCollectorRepository
import com.example.sdkcollectorlab.data.TriggerSpec
import com.example.sdkcollectorlab.data.clearSelectedFields
import com.example.sdkcollectorlab.data.addExtraParam
import com.example.sdkcollectorlab.data.selectFields
import com.example.sdkcollectorlab.data.removeExtraParam
import com.example.sdkcollectorlab.data.toggleSelectedField
import com.example.sdkcollectorlab.data.toggleWatchFieldSelection
import com.example.sdkcollectorlab.data.updateExtraParamKey
import com.example.sdkcollectorlab.data.updateExtraParamValue
import com.example.sdkcollectorlab.logging.LogExporter
import com.example.sdkcollectorlab.logging.TimelineLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val interactionExperimentFieldKeys = listOf(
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

data class MainUiState(
    val selectedPage: AppPage = AppPage.DASHBOARD,
    val experimentSpec: ExperimentSpec = ExperimentSpec(
        experimentName = "默认测试",
        trigger = TriggerSpec(actionType = ActionTypes.COLLECT_SELECTED_FIELDS),
        context = ContextSpec(inputMode = "manual"),
        selectedFieldKeys = listOf("device.brand", "device.model", "network.type", "clipboard.summary"),
        watchFields = listOf("device.brand", "device.model", "network.type"),
    ),
    val fieldSearchQuery: String = "",
    val selectedCategoryId: String = "basic_info",
    val sdkInitialized: Boolean = false,
    val sdkInitState: SdkInitState = SdkInitState.NOT_INITIALIZED,
    val sdkInitStatusMessage: String? = null,
    val permissions: List<PermissionStatus> = emptyList(),
    val networkStatus: NetworkStatus = NetworkStatus(false, "Unknown"),
    val isAppInForeground: Boolean = true,
    val isRunning: Boolean = false,
    val results: List<ExperimentResult> = emptyList(),
    val timeline: List<com.example.sdkcollectorlab.data.TimelineEvent> = emptyList(),
    val presets: List<ExperimentPreset> = emptyList(),
    val lastExportRecord: ExportRecord? = null,
    val exportStatus: ExportStatus = ExportStatus.IDLE,
    val exportStatusMessage: String? = null,
    val latestMessage: String? = null,
)

class MainViewModel(
    private val repository: SdkCollectorRepository,
    private val timelineLogger: TimelineLogger,
    private val logExporter: LogExporter,
    private val store: ExperimentLabStore,
    permissionsFlow: StateFlow<List<PermissionStatus>>,
    networkFlow: StateFlow<NetworkStatus>,
    appForegroundFlow: StateFlow<Boolean>,
) : ViewModel() {
    private val initialSpec = store.loadLatestSpec() ?: MainUiState().experimentSpec

    private val _formState = MutableStateFlow(
        MainUiState(
            experimentSpec = initialSpec,
            permissions = permissionsFlow.value,
            networkStatus = networkFlow.value,
            isAppInForeground = appForegroundFlow.value,
            presets = store.loadPresets(),
            lastExportRecord = store.loadLastExportRecord(),
        ),
    )

    val uiState: StateFlow<MainUiState> = combine(
        combine(
            combine(_formState, repository.sdkInitialized) { base, sdkInitialized ->
                base to sdkInitialized
            },
            repository.results,
        ) { (base, sdkInitialized), results ->
            Triple(base, sdkInitialized, results)
        },
        combine(
            combine(timelineLogger.events, permissionsFlow) { timeline, permissions ->
                timeline to permissions
            },
            combine(networkFlow, appForegroundFlow) { network, isForeground ->
                network to isForeground
            },
        ) { (timeline, permissions), (network, isForeground) ->
            StateSidePart(
                timeline = timeline,
                permissions = permissions,
                network = network,
                isForeground = isForeground,
            )
        },
    ) { (base, sdkInitialized, results), sidePart ->
        val initState = when {
            base.sdkInitState == SdkInitState.INITIALIZING -> SdkInitState.INITIALIZING
            sdkInitialized -> SdkInitState.INITIALIZED
            base.sdkInitState == SdkInitState.FAILED -> SdkInitState.FAILED
            else -> SdkInitState.NOT_INITIALIZED
        }
        base.copy(
            sdkInitialized = sdkInitialized,
            sdkInitState = initState,
            results = results,
            timeline = sidePart.timeline,
            permissions = sidePart.permissions,
            networkStatus = sidePart.network,
            isAppInForeground = sidePart.isForeground,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = _formState.value,
    )

    fun selectPage(page: AppPage) {
        updateState(_formState.value.copy(selectedPage = page))
    }

    fun updateExperimentName(value: String) {
        updateSpec { copy(experimentName = value) }
    }

    fun updateFieldSearchQuery(value: String) {
        updateState(_formState.value.copy(fieldSearchQuery = value))
    }

    fun selectCategory(categoryId: String) {
        updateState(_formState.value.copy(selectedCategoryId = categoryId))
    }

    fun toggleFieldSelection(key: String) {
        updateSpec { toggleSelectedField(key).copy(trigger = trigger.copy(actionType = ActionTypes.COLLECT_SELECTED_FIELDS)) }
    }

    fun selectFields(keys: List<String>) {
        updateSpec { selectFields(keys).copy(trigger = trigger.copy(actionType = ActionTypes.COLLECT_SELECTED_FIELDS)) }
    }

    fun clearSelectedFields() {
        updateSpec { clearSelectedFields().copy(trigger = trigger.copy(actionType = ActionTypes.COLLECT_SELECTED_FIELDS)) }
    }

    fun toggleWatchField(key: String) {
        updateSpec { toggleWatchFieldSelection(key) }
    }

    fun updateDelay(value: String) {
        updateSpec {
            copy(trigger = trigger.copy(delaySeconds = value.toIntOrNull() ?: 0))
        }
    }

    fun updateRepeat(value: String) {
        updateSpec {
            copy(trigger = trigger.copy(repeatCount = value.toIntOrNull() ?: 1))
        }
    }

    fun updateInterval(value: String) {
        updateSpec {
            copy(trigger = trigger.copy(intervalSeconds = value.toIntOrNull() ?: 0))
        }
    }

    fun updateInputText(value: String) {
        updateSpec { copy(context = context.copy(inputText = value)) }
    }

    fun updateInputMode(value: String) {
        updateSpec { copy(context = context.copy(inputMode = value)) }
    }

    fun updateSource(value: String) {
        updateSpec { copy(context = context.copy(source = value)) }
    }

    fun updateScene(value: String) {
        updateSpec { copy(context = context.copy(scene = value)) }
    }

    fun updateClickX(value: String) {
        updateSpec { copy(context = context.copy(clickX = value)) }
    }

    fun updateClickY(value: String) {
        updateSpec { copy(context = context.copy(clickY = value)) }
    }

    fun updateGyroscopeEnabled(value: Boolean) {
        updateSpec { copy(context = context.copy(gyroscopeEnabled = value)) }
    }

    fun updateExtraParamKey(index: Int, value: String) {
        updateSpec { updateExtraParamKey(index, value) }
    }

    fun updateExtraParamValue(index: Int, value: String) {
        updateSpec { updateExtraParamValue(index, value) }
    }

    fun removeExtraParam(index: Int) {
        updateSpec { removeExtraParam(index) }
    }

    fun addExtraParam() {
        updateSpec { addExtraParam() }
    }

    fun savePreset() {
        val presets = store.savePreset(_formState.value.experimentSpec)
        updateState(
            _formState.value.copy(
                presets = presets,
                latestMessage = "模板已保存：${_formState.value.experimentSpec.experimentName.ifBlank { "未命名测试" }}",
            ),
        )
    }

    fun loadPreset(preset: ExperimentPreset) {
        updateState(
            _formState.value.copy(
                experimentSpec = preset.spec,
                latestMessage = "模板已加载：${preset.name}",
            ),
        )
    }

    fun initializeSdk() {
        executeWithActionType(ActionTypes.INITIALIZE)
    }

    fun execute() {
        executeWithActionType(ActionTypes.COLLECT_SELECTED_FIELDS)
    }

    fun executeInteractionExperiment(sceneTags: List<String>) {
        val baseSpec = _formState.value.experimentSpec
        val mergedWatchFields = (baseSpec.watchFields + interactionExperimentFieldKeys).distinct()
        val interactionSpec = baseSpec.copy(
            context = baseSpec.context.copy(scene = sceneTags.joinToString(",")),
            trigger = baseSpec.trigger.normalized().copy(actionType = ActionTypes.COLLECT_SELECTED_FIELDS),
            selectedFieldKeys = (baseSpec.selectedFieldKeys + interactionExperimentFieldKeys).distinct(),
            watchFields = mergedWatchFields,
            recordAsFormalResult = true,
        )
        executeSpec(interactionSpec)
    }

    private fun executeWithActionType(actionType: String) {
        val spec = _formState.value.experimentSpec.copy(
            trigger = _formState.value.experimentSpec.trigger.normalized().copy(actionType = actionType),
            recordAsFormalResult = false,
        )
        executeSpec(spec)
    }

    private fun executeSpec(spec: ExperimentSpec) {
        if (spec.trigger.actionType == ActionTypes.COLLECT_SELECTED_FIELDS && spec.selectedFieldKeys.isEmpty()) {
            updateState(
                _formState.value.copy(
                    latestMessage = "请先勾选至少一个字段，再执行测试。",
                ),
            )
            return
        }
        val sdkInitialized = repository.sdkInitialized.value
        if (!sdkInitialized && spec.trigger.actionType != ActionTypes.INITIALIZE) {
            updateState(
                _formState.value.copy(
                    latestMessage = "基础环境尚未就绪，请稍等或重试后再执行测试。",
                ),
            )
            return
        }
        updateState(
            _formState.value.copy(
                isRunning = true,
                sdkInitState = if (spec.trigger.actionType == ActionTypes.INITIALIZE) SdkInitState.INITIALIZING else _formState.value.sdkInitState,
                sdkInitStatusMessage = if (spec.trigger.actionType == ActionTypes.INITIALIZE) "基础环境准备中" else _formState.value.sdkInitStatusMessage,
                latestMessage = "正在执行 ${spec.experimentName.ifBlank { "未命名测试" }}...",
            ),
        )
        viewModelScope.launch {
            val results = repository.execute(spec)
            val latest = results.lastOrNull()
            updateState(
                _formState.value.copy(
                    isRunning = false,
                    sdkInitState = latest?.let {
                        when {
                            it.actionType == ActionTypes.INITIALIZE && it.success -> SdkInitState.INITIALIZED
                            it.actionType == ActionTypes.INITIALIZE && !it.success -> SdkInitState.FAILED
                            else -> _formState.value.sdkInitState
                        }
                    } ?: _formState.value.sdkInitState,
                    sdkInitStatusMessage = latest?.let {
                        when {
                            it.actionType == ActionTypes.INITIALIZE && it.success -> "基础环境已就绪"
                            it.actionType == ActionTypes.INITIALIZE && !it.success -> it.resultMessage
                            else -> _formState.value.sdkInitStatusMessage
                        }
                    } ?: _formState.value.sdkInitStatusMessage,
                    latestMessage = latest?.let {
                        if (it.success) {
                            if (it.actionType == ActionTypes.INITIALIZE) {
                                "基础环境准备完成。${it.resultMessage}"
                            } else {
                                "${it.experimentName.ifBlank { "未命名测试" }} 已完成：${it.durationMs}ms"
                            }
                        } else {
                            "${it.experimentName.ifBlank { "未命名测试" }} 失败：${it.resultMessage}"
                        }
                    } ?: "没有返回结果。",
                ),
            )
        }
    }

    fun export(format: ExportFormat) {
        updateState(
            _formState.value.copy(
                exportStatus = ExportStatus.EXPORTING,
                exportStatusMessage = "导出中：正在生成 ${format.name} 文件...",
                latestMessage = "导出中：正在生成 ${format.name} 文件...",
            ),
        )
        viewModelScope.launch {
            val snapshot = uiState.value
            val result = logExporter.export(format, snapshot.results, snapshot.timeline)
            result.fold(
                onSuccess = { exportRecord ->
                    store.saveLastExportRecord(exportRecord)
                    timelineLogger.log(
                        category = "export",
                        message = "Exported ${exportRecord.fileName} to ${exportRecord.filePath}",
                    )
                    updateState(
                        _formState.value.copy(
                            lastExportRecord = exportRecord,
                            exportStatus = ExportStatus.SUCCESS,
                            exportStatusMessage = "导出成功：${exportRecord.fileName}",
                            latestMessage = "导出成功：${exportRecord.fileName} @ ${exportRecord.filePath}",
                        ),
                    )
                },
                onFailure = { throwable ->
                    timelineLogger.log(
                        category = "export",
                        level = com.example.sdkcollectorlab.data.LogLevel.ERROR,
                        message = "Export failed: ${throwable.message}",
                    )
                    updateState(
                        _formState.value.copy(
                            exportStatus = ExportStatus.FAILURE,
                            exportStatusMessage = "导出失败：${throwable.message}",
                            latestMessage = "导出失败：${throwable.message}",
                        ),
                    )
                },
            )
        }
    }

    private fun updateSpec(transform: ExperimentSpec.() -> ExperimentSpec) {
        val nextSpec = _formState.value.experimentSpec.transform()
        updateState(_formState.value.copy(experimentSpec = nextSpec))
    }

    private fun updateState(newState: MainUiState) {
        _formState.value = newState
        store.saveLatestSpec(newState.experimentSpec)
    }
}

private data class StateSidePart(
    val timeline: List<com.example.sdkcollectorlab.data.TimelineEvent>,
    val permissions: List<PermissionStatus>,
    val network: NetworkStatus,
    val isForeground: Boolean,
)

class MainViewModelFactory(
    private val repository: SdkCollectorRepository,
    private val timelineLogger: TimelineLogger,
    private val logExporter: LogExporter,
    private val store: ExperimentLabStore,
    private val permissionsFlow: StateFlow<List<PermissionStatus>>,
    private val networkFlow: StateFlow<NetworkStatus>,
    private val appForegroundFlow: StateFlow<Boolean>,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return MainViewModel(
            repository = repository,
            timelineLogger = timelineLogger,
            logExporter = logExporter,
            store = store,
            permissionsFlow = permissionsFlow,
            networkFlow = networkFlow,
            appForegroundFlow = appForegroundFlow,
        ) as T
    }
}
