package com.example.sdkcollectorlab

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.sdkcollectorlab.data.AppLifecycleMonitor
import com.example.sdkcollectorlab.data.AppPage
import com.example.sdkcollectorlab.data.SharedPreferencesExperimentLabStore
import com.example.sdkcollectorlab.data.NetworkStatus
import com.example.sdkcollectorlab.data.NetworkStatusProvider
import com.example.sdkcollectorlab.data.PermissionStatus
import com.example.sdkcollectorlab.data.PermissionStatusProvider
import com.example.sdkcollectorlab.data.SdkCollectorRepository
import com.example.sdkcollectorlab.logging.InMemoryTimelineLogger
import com.example.sdkcollectorlab.logging.LogExporter
import com.example.sdkcollectorlab.sdk.FakeSdkCollector
import com.example.sdkcollectorlab.ui.screens.DashboardScreen
import com.example.sdkcollectorlab.ui.screens.ResultScreen
import com.example.sdkcollectorlab.ui.screens.TimelineScreen
import com.example.sdkcollectorlab.ui.theme.SDKCollectorLabTheme
import com.example.sdkcollectorlab.viewmodel.MainViewModel
import com.example.sdkcollectorlab.viewmodel.MainViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

class MainActivity : ComponentActivity() {
    private val lifecycleMonitor = AppLifecycleMonitor()
    private lateinit var permissionProvider: PermissionStatusProvider
    private lateinit var permissionFlow: MutableStateFlow<List<PermissionStatus>>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        lifecycleMonitor.start()

        permissionProvider = PermissionStatusProvider(this)
        val logger = InMemoryTimelineLogger()
        val store = SharedPreferencesExperimentLabStore(this)
        val repository = SdkCollectorRepository(
            sdkCollector = FakeSdkCollector(),
            logger = logger,
        )
        val networkFlow = NetworkStatusProvider(this)
            .observe()
            .stateIn(
                scope = lifecycleScope,
                started = SharingStarted.Eagerly,
                initialValue = NetworkStatus(false, "Unknown"),
            )
        permissionFlow = MutableStateFlow(permissionProvider.snapshot())

        setContent {
            SDKCollectorLabTheme {
                val viewModel: MainViewModel = viewModel(
                    factory = MainViewModelFactory(
                        repository = repository,
                        timelineLogger = logger,
                        logExporter = LogExporter(applicationContext),
                        store = store,
                        permissionsFlow = permissionFlow,
                        networkFlow = networkFlow,
                        appForegroundFlow = lifecycleMonitor.isForeground,
                    ),
                )
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                Column(modifier = Modifier.fillMaxSize()) {
                    TabRow(selectedTabIndex = state.selectedPage.ordinal) {
                        AppPage.entries.forEach { page ->
                            Tab(
                                selected = state.selectedPage == page,
                                onClick = { viewModel.selectPage(page) },
                                text = { Text(page.title) },
                            )
                        }
                    }
                    when (state.selectedPage) {
                        AppPage.DASHBOARD -> DashboardScreen(
                            state = state,
                            onExperimentNameChange = viewModel::updateExperimentName,
                            onActionTypeChange = viewModel::updateActionType,
                            onDelayChange = viewModel::updateDelay,
                            onRepeatChange = viewModel::updateRepeat,
                            onIntervalChange = viewModel::updateInterval,
                            onInputTextChange = viewModel::updateInputText,
                            onInputModeChange = viewModel::updateInputMode,
                            onSourceChange = viewModel::updateSource,
                            onSceneChange = viewModel::updateScene,
                            onClickXChange = viewModel::updateClickX,
                            onClickYChange = viewModel::updateClickY,
                            onGyroscopeToggle = viewModel::updateGyroscopeEnabled,
                            onAddExtraParam = viewModel::addExtraParam,
                            onUpdateExtraKey = viewModel::updateExtraParamKey,
                            onUpdateExtraValue = viewModel::updateExtraParamValue,
                            onRemoveExtra = viewModel::removeExtraParam,
                            onAddWatchField = viewModel::addWatchField,
                            onUpdateWatchField = viewModel::updateWatchField,
                            onRemoveWatchField = viewModel::removeWatchField,
                            onSavePreset = viewModel::savePreset,
                            onLoadPreset = viewModel::loadPreset,
                            onExecute = viewModel::execute,
                            onExport = viewModel::export,
                        )

                        AppPage.TIMELINE -> TimelineScreen(state.timeline)
                        AppPage.RESULT -> ResultScreen(state.results.firstOrNull())
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::permissionFlow.isInitialized) {
            permissionFlow.value = permissionProvider.snapshot()
        }
    }
}
