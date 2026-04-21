package com.example.sdkcollectorlab

import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.sdkcollectorlab.data.AppLifecycleMonitor
import com.example.sdkcollectorlab.data.AppPage
import com.example.sdkcollectorlab.data.SharedPreferencesExperimentLabStore
import com.example.sdkcollectorlab.data.NetworkStatus
import com.example.sdkcollectorlab.data.NetworkStatusProvider
import com.example.sdkcollectorlab.data.EdgeRiskScorer
import com.example.sdkcollectorlab.data.PageSessionRecorder
import com.example.sdkcollectorlab.data.PageSessionDefinition
import com.example.sdkcollectorlab.data.PermissionStatus
import com.example.sdkcollectorlab.data.PermissionStatusProvider
import com.example.sdkcollectorlab.data.SdkCollectorRepository
import com.example.sdkcollectorlab.data.SdkInitState
import com.example.sdkcollectorlab.data.AndroidSystemFieldCollector
import com.example.sdkcollectorlab.data.InteractionSignalRecorder
import com.example.sdkcollectorlab.logging.InMemoryTimelineLogger
import com.example.sdkcollectorlab.logging.LogExporter
import com.example.sdkcollectorlab.sdk.FakeSdkCollector
import com.example.sdkcollectorlab.ui.screens.DashboardScreen
import com.example.sdkcollectorlab.ui.screens.InteractionExperimentScreen
import com.example.sdkcollectorlab.ui.screens.ResultScreen
import com.example.sdkcollectorlab.ui.theme.SDKCollectorLabTheme
import com.example.sdkcollectorlab.viewmodel.MainViewModel
import com.example.sdkcollectorlab.viewmodel.MainViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset

class MainActivity : ComponentActivity() {
    private val lifecycleMonitor = AppLifecycleMonitor()
    private lateinit var permissionProvider: PermissionStatusProvider
    private lateinit var permissionFlow: MutableStateFlow<List<PermissionStatus>>
    private lateinit var interactionRecorder: InteractionSignalRecorder
    private lateinit var pageSessionRecorder: PageSessionRecorder

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        lifecycleMonitor.start()

        permissionProvider = PermissionStatusProvider(this)
        interactionRecorder = InteractionSignalRecorder(applicationContext)
        pageSessionRecorder = PageSessionRecorder(interactionRecorder)
        val logger = InMemoryTimelineLogger()
        val store = SharedPreferencesExperimentLabStore(this)
        val networkFlow = NetworkStatusProvider(this)
            .observe()
            .stateIn(
                scope = lifecycleScope,
                started = SharingStarted.Eagerly,
                initialValue = NetworkStatus(false, "Unknown"),
            )
        permissionFlow = MutableStateFlow(permissionProvider.snapshot())
        val fieldCollector = AndroidSystemFieldCollector(
            appContext = applicationContext,
            activityProvider = { this },
            permissionsProvider = { permissionFlow.value },
            networkProvider = { networkFlow.value },
            isForegroundProvider = { lifecycleMonitor.isForeground.value },
            interactionRecorder = interactionRecorder,
            pageSessionProvider = pageSessionRecorder::snapshot,
        )
        val repository = SdkCollectorRepository(
            sdkCollector = FakeSdkCollector(),
            fieldCollector = fieldCollector,
            edgeRiskScorer = EdgeRiskScorer(),
            logger = logger,
        )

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
                val pageSessionSnapshot by pageSessionRecorder.snapshotFlow.collectAsStateWithLifecycle()
                val autoPrepared = rememberSaveable { mutableStateOf(false) }

                LaunchedEffect(state.sdkInitState) {
                    if (!autoPrepared.value && state.sdkInitState == SdkInitState.NOT_INITIALIZED) {
                        autoPrepared.value = true
                        viewModel.initializeSdk()
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                ) {
                    TabRow(
                        selectedTabIndex = state.selectedPage.ordinal,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                        divider = {},
                        indicator = { tabPositions ->
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[state.selectedPage.ordinal]),
                                color = MaterialTheme.colorScheme.primary,
                                height = 3.dp,
                            )
                        },
                    ) {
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
                            onFieldSearchChange = viewModel::updateFieldSearchQuery,
                            onSelectCategory = viewModel::selectCategory,
                            onToggleFieldSelection = viewModel::toggleFieldSelection,
                            onSelectCategoryFields = viewModel::selectFields,
                            onClearSelectedFields = viewModel::clearSelectedFields,
                            onToggleWatchField = viewModel::toggleWatchField,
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
                            onSavePreset = viewModel::savePreset,
                            onLoadPreset = viewModel::loadPreset,
                            onUiClick = interactionRecorder::recordUiClick,
                            onUiFocusChange = interactionRecorder::recordFocusChange,
                            onUiTextChange = interactionRecorder::recordTextChange,
                        )

                        AppPage.INTERACTION -> InteractionExperimentScreen(
                            snapshot = pageSessionSnapshot,
                            onSessionStart = {
                                pageSessionRecorder.beginSession(
                                    PageSessionDefinition(
                                        pageName = "interaction_experiment",
                                        entrySource = "tab_interaction",
                                        submitActionTag = "interaction.submit",
                                    ),
                                )
                            },
                            onSubmit = {
                                pageSessionRecorder.completeSession()
                                viewModel.executeInteractionExperiment(pageSessionSnapshot.sceneTags)
                                viewModel.selectPage(AppPage.RESULT)
                            },
                            onReset = {
                                pageSessionRecorder.recordControlClick("interaction.reset")
                                pageSessionRecorder.resetSession()
                                viewModel.updateScene("")
                            },
                            onUiClick = pageSessionRecorder::recordUiClick,
                            onControlClick = pageSessionRecorder::recordControlClick,
                            onSyntheticTap = pageSessionRecorder::recordSyntheticTap,
                            onSyntheticSwipe = pageSessionRecorder::recordSyntheticSwipe,
                            onAddSceneTag = pageSessionRecorder::addSceneTag,
                            onMarkActiveZone = pageSessionRecorder::markActiveZone,
                            onUiFocusChange = pageSessionRecorder::recordFocusChange,
                            onUiTextChange = pageSessionRecorder::recordTextChange,
                            onMarkInputSource = pageSessionRecorder::markNextInputSource,
                        )
                        AppPage.RESULT -> ResultScreen(
                            results = state.results,
                            timeline = state.timeline,
                        )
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

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (::pageSessionRecorder.isInitialized) {
            pageSessionRecorder.recordMotionEvent(ev)
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (::pageSessionRecorder.isInitialized) {
            pageSessionRecorder.recordKeyEvent(event)
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (::pageSessionRecorder.isInitialized) {
            pageSessionRecorder.recordFocusChange("window", hasFocus)
        }
    }
}
