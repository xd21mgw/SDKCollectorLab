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
import com.example.sdkcollectorlab.data.NetworkStatus
import com.example.sdkcollectorlab.data.PermissionStatus
import com.example.sdkcollectorlab.data.SdkCollectorRepository
import com.example.sdkcollectorlab.data.TriggerSpec
import com.example.sdkcollectorlab.data.addExtraParam
import com.example.sdkcollectorlab.data.addWatchField
import com.example.sdkcollectorlab.data.removeExtraParam
import com.example.sdkcollectorlab.data.removeWatchField
import com.example.sdkcollectorlab.data.updateExtraParamKey
import com.example.sdkcollectorlab.data.updateExtraParamValue
import com.example.sdkcollectorlab.data.updateWatchField
import com.example.sdkcollectorlab.logging.LogExporter
import com.example.sdkcollectorlab.logging.TimelineLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
    val selectedPage: AppPage = AppPage.DASHBOARD,
    val experimentSpec: ExperimentSpec = ExperimentSpec(
        experimentName = "Default Experiment",
        trigger = TriggerSpec(actionType = ActionTypes.COLLECT_ALL),
        context = ContextSpec(inputMode = "manual"),
        watchFields = listOf("sdkPayload.brand", "sdkPayload.model"),
    ),
    val sdkInitialized: Boolean = false,
    val permissions: List<PermissionStatus> = emptyList(),
    val networkStatus: NetworkStatus = NetworkStatus(false, "Unknown"),
    val isAppInForeground: Boolean = true,
    val isRunning: Boolean = false,
    val results: List<ExperimentResult> = emptyList(),
    val timeline: List<com.example.sdkcollectorlab.data.TimelineEvent> = emptyList(),
    val presets: List<ExperimentPreset> = emptyList(),
    val lastExportRecord: ExportRecord? = null,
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
        base.copy(
            sdkInitialized = sdkInitialized,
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

    fun updateActionType(value: String) {
        updateSpec { copy(trigger = trigger.copy(actionType = value)) }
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

    fun addExtraParam() {
        updateSpec { addExtraParam() }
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

    fun addWatchField() {
        updateSpec { addWatchField() }
    }

    fun updateWatchField(index: Int, value: String) {
        updateSpec { updateWatchField(index, value) }
    }

    fun removeWatchField(index: Int) {
        updateSpec { removeWatchField(index) }
    }

    fun savePreset() {
        val presets = store.savePreset(_formState.value.experimentSpec)
        updateState(
            _formState.value.copy(
                presets = presets,
                latestMessage = "Preset saved: ${_formState.value.experimentSpec.experimentName.ifBlank { "(unnamed)" }}",
            ),
        )
    }

    fun loadPreset(preset: ExperimentPreset) {
        updateState(
            _formState.value.copy(
                experimentSpec = preset.spec,
                latestMessage = "Preset loaded: ${preset.name}",
            ),
        )
    }

    fun execute() {
        val spec = _formState.value.experimentSpec.copy(
            trigger = _formState.value.experimentSpec.trigger.normalized(),
        )
        updateState(
            _formState.value.copy(
                isRunning = true,
                latestMessage = "Running ${spec.experimentName}/${spec.trigger.actionType}...",
            ),
        )
        viewModelScope.launch {
            val results = repository.execute(spec)
            val latest = results.lastOrNull()
            updateState(
                _formState.value.copy(
                    isRunning = false,
                    latestMessage = latest?.let {
                        if (it.success) {
                            "${it.experimentName} finished: ${it.durationMs}ms"
                        } else {
                            "${it.experimentName} failed: ${it.resultMessage}"
                        }
                    } ?: "No execution result.",
                ),
            )
        }
    }

    fun export(format: ExportFormat) {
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
                            latestMessage = "Export success: ${exportRecord.fileName} @ ${exportRecord.filePath}",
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
                            latestMessage = "Export failed: ${throwable.message}",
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
