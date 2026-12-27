package com.ecosystemku.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ecosystemku.assistant.data.audio.RemMediaPlaybackService
import com.ecosystemku.assistant.device.AndroidDeviceBridge
import com.ecosystemku.assistant.device.DeviceActionEvent
import com.ecosystemku.assistant.notifications.DailyOsNotificationHelper
import com.ecosystemku.assistant.ui.apps.AppsHubScreen
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyScreen
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsScreen
import com.ecosystemku.assistant.ui.apps.hesych.HesychScreen
import com.ecosystemku.assistant.ui.apps.hesych.HesychViewModel
import com.ecosystemku.assistant.ui.apps.ideku.IdekuScreen
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuScreen
import com.ecosystemku.assistant.ui.apps.kronik.KronikScreen
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuScreen
import com.ecosystemku.assistant.ui.asisten.AsistenScreen
import com.ecosystemku.assistant.ui.asisten.AsistenUiState
import com.ecosystemku.assistant.ui.asisten.AsistenViewModel
import com.ecosystemku.assistant.ui.asisten.ListeningPlayerSheet
import com.ecosystemku.assistant.ui.asisten.RemCallScreen
import com.ecosystemku.assistant.ui.components.LocalRemToast
import com.ecosystemku.assistant.ui.components.RemAlertDialog
import com.ecosystemku.assistant.ui.components.RemAlertTone
import com.ecosystemku.assistant.ui.components.RemToastController
import com.ecosystemku.assistant.ui.components.RemToastHost
import com.ecosystemku.assistant.ui.kg.KnowledgeGraphScreen
import com.ecosystemku.assistant.ui.navigation.AppTab
import com.ecosystemku.assistant.ui.navigation.EcosystemBottomNavBar
import com.ecosystemku.assistant.ui.setelan.SetelanScreen
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.EcosystemKuTheme

class MainActivity : FragmentActivity() {
    private var pendingLaunchAction by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extractLaunchAction(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            EcosystemKuShell(
                pendingLaunchAction = pendingLaunchAction,
                onConsumeLaunchAction = { pendingLaunchAction = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractLaunchAction(intent)
    }

    private fun extractLaunchAction(intent: Intent?) {
        if (intent?.getBooleanExtra(RemMediaPlaybackService.EXTRA_OPEN_LISTENING_PLAYER, false) == true) {
            intent.removeExtra(RemMediaPlaybackService.EXTRA_OPEN_LISTENING_PLAYER)
            pendingLaunchAction = RemMediaPlaybackService.EXTRA_OPEN_LISTENING_PLAYER
            return
        }
        val action = intent?.getStringExtra(DailyOsNotificationHelper.EXTRA_LAUNCH_ACTION)
        if (!action.isNullOrBlank()) {
            intent.removeExtra(DailyOsNotificationHelper.EXTRA_LAUNCH_ACTION)
            pendingLaunchAction = action
        }
    }
}

@Composable
fun EcosystemKuShell(
    asistenViewModel: AsistenViewModel = viewModel(),
    hesychViewModel: HesychViewModel = viewModel(),
    pendingLaunchAction: String? = null,
    onConsumeLaunchAction: () -> Unit = {}
) {
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.ASISTEN) }
    var showKronik by rememberSaveable { mutableStateOf(false) }
    var showLinkku by rememberSaveable { mutableStateOf(false) }
    var showCuciMoney by rememberSaveable { mutableStateOf(false) }
    var showIdeku by rememberSaveable { mutableStateOf(false) }
    var showDailyOs by rememberSaveable { mutableStateOf(false) }
    var showHesych by rememberSaveable { mutableStateOf(false) }
    var showKontenKu by rememberSaveable { mutableStateOf(false) }
    var showKnowledgeGraph by rememberSaveable { mutableStateOf(false) }
    val asistenState by asistenViewModel.uiState.collectAsStateWithLifecycle()
    val listeningState by asistenViewModel.listeningPlayerState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingPermissionLabel by remember { mutableStateOf("") }
    val devicePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val lbl = pendingPermissionLabel.ifBlank { "Perangkat" }
        pendingPermissionLabel = ""
        if (granted) {
            if (lbl == "Musik") {
                asistenViewModel.onAudioPermissionGranted()
            } else {
                asistenViewModel.showBannerMessage("Izin $lbl aktif, silakan tanya Rem lagi")
            }
        } else {
            asistenViewModel.showBannerMessage("Izin $lbl ditolak di perangkat")
        }
    }
    val callAudioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            asistenViewModel.startCallMode()
        } else {
            asistenViewModel.showBannerMessage("Izin mikrofon diperlukan untuk Mode Telepon")
        }
    }

    EcosystemKuTheme(themeMode = asistenState.themeMode) {
        val kronikActions = remember(asistenViewModel) { asistenViewModel.createKronikActions() }
        val linkkuActions = remember(asistenViewModel) { asistenViewModel.createLinkkuActions() }
        val cuciMoneyActions = remember(asistenViewModel) { asistenViewModel.createCuciMoneyActions() }
        val idekuActions = remember(asistenViewModel) { asistenViewModel.createIdekuActions() }
        val dailyOsActions = remember(asistenViewModel) { asistenViewModel.createDailyOsActions() }
        val toastController = remember { RemToastController() }
        val kontenKuActions = remember(asistenViewModel) { asistenViewModel.createKontenKuActions() }
        val wrappedKontenKuActions = remember(kontenKuActions, asistenViewModel, toastController) {
            kontenKuActions.copy(
                onStartHandoff = { item, evaluateMode ->
                    if (asistenViewModel.uiState.value.isThinking) {
                        toastController.warning("Tunggu Rem selesai menjawab dulu sebelum membuka sesi baru")
                    } else if (asistenViewModel.startKontenHandoffSession(item, evaluateMode)) {
                        showKontenKu = false
                        selectedTab = AppTab.ASISTEN
                    }
                }
            )
        }
        var activeStressTestSeed by remember {
            mutableStateOf<Pair<com.ecosystemku.assistant.ui.components.StressPreviewMode, com.ecosystemku.assistant.domain.stresstest.StressTestScenario>?>(null)
        }
        val blockerInteraction = remember { MutableInteractionSource() }
        val lifecycleOwner = LocalLifecycleOwner.current
        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current
        val isAsistenActive = selectedTab == AppTab.ASISTEN &&
            !asistenState.isCallModeActive &&
            !asistenState.showListeningPlayer &&
            !showKronik && !showLinkku && !showCuciMoney && !showIdeku &&
            !showDailyOs && !showHesych && !showKontenKu && !showKnowledgeGraph
        val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        var wasImeVisible by remember { mutableStateOf(false) }
        var showLlmSetupAlert by remember { mutableStateOf(false) }

        fun closeAllModuleOverlays() {
            showKronik = false
            showLinkku = false
            showCuciMoney = false
            showIdeku = false
            showDailyOs = false
            showHesych = false
            showKontenKu = false
            showKnowledgeGraph = false
        }

        DisposableEffect(showHesych) {
            val win = (context as? Activity)?.window
            if (showHesych) {
                win?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                win?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            onDispose {
                win?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }

        val keepScreenOnForCall = asistenState.isCallModeActive && !asistenState.callBackgroundEnabled
        DisposableEffect(keepScreenOnForCall) {
            val win = (context as? Activity)?.window
            if (keepScreenOnForCall) {
                win?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                win?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            onDispose {
                win?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }

        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> asistenViewModel.setForegroundActive(true)
                    Lifecycle.Event.ON_STOP -> {
                        asistenViewModel.setForegroundActive(false)
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                    }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        LaunchedEffect(imeVisible) {
            if (wasImeVisible && !imeVisible) {
                focusManager.clearFocus(force = true)
            }
            wasImeVisible = imeVisible
        }

        LaunchedEffect(isAsistenActive) {
            asistenViewModel.setAsistenTabActive(isAsistenActive)
            if (!isAsistenActive) {
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
            }
        }

        LaunchedEffect(pendingLaunchAction) {
            when (pendingLaunchAction) {
                DailyOsNotificationHelper.ACTION_KENALI_AKU -> {
                    onConsumeLaunchAction()
                    closeAllModuleOverlays()
                    selectedTab = AppTab.ASISTEN
                    asistenViewModel.startKenaliAkuSession()
                }
                DailyOsNotificationHelper.ACTION_OPEN_CHECKIN -> {
                    onConsumeLaunchAction()
                    closeAllModuleOverlays()
                    selectedTab = AppTab.ASISTEN
                    asistenViewModel.startProactiveCheckInSession()
                }
                DailyOsNotificationHelper.ACTION_OPEN_DAILYOS -> {
                    onConsumeLaunchAction()
                    closeAllModuleOverlays()
                    showDailyOs = true
                }
                DailyOsNotificationHelper.ACTION_OPEN_CUCIMONEY -> {
                    onConsumeLaunchAction()
                    closeAllModuleOverlays()
                    showCuciMoney = true
                }
                DailyOsNotificationHelper.ACTION_OPEN_IDEKU -> {
                    onConsumeLaunchAction()
                    closeAllModuleOverlays()
                    showIdeku = true
                }
                DailyOsNotificationHelper.ACTION_OPEN_KRONIK -> {
                    onConsumeLaunchAction()
                    closeAllModuleOverlays()
                    showKronik = true
                }
                DailyOsNotificationHelper.ACTION_OPEN_LINKKU -> {
                    onConsumeLaunchAction()
                    closeAllModuleOverlays()
                    showLinkku = true
                }
                DailyOsNotificationHelper.ACTION_OPEN_KONTENKU -> {
                    onConsumeLaunchAction()
                    closeAllModuleOverlays()
                    showKontenKu = true
                }
                DailyOsNotificationHelper.ACTION_OPEN_ASISTEN -> {
                    onConsumeLaunchAction()
                    closeAllModuleOverlays()
                    selectedTab = AppTab.ASISTEN
                }
                DailyOsNotificationHelper.ACTION_PREFILL_CUCI -> {
                    onConsumeLaunchAction()
                    closeAllModuleOverlays()
                    selectedTab = AppTab.ASISTEN
                    asistenViewModel.openChatWithPrefill("@cuci ")
                }
                DailyOsNotificationHelper.ACTION_PREFILL_TODO -> {
                    onConsumeLaunchAction()
                    closeAllModuleOverlays()
                    selectedTab = AppTab.ASISTEN
                    asistenViewModel.openChatWithPrefill("@todo ")
                }
                DailyOsNotificationHelper.ACTION_PREFILL_HABIT -> {
                    onConsumeLaunchAction()
                    closeAllModuleOverlays()
                    selectedTab = AppTab.ASISTEN
                    asistenViewModel.openChatWithPrefill("@habit ")
                }
                RemMediaPlaybackService.EXTRA_OPEN_LISTENING_PLAYER -> {
                    onConsumeLaunchAction()
                    closeAllModuleOverlays()
                    selectedTab = AppTab.ASISTEN
                    asistenViewModel.openListeningPlayer()
                }
                DailyOsNotificationHelper.ACTION_START_CALL -> {
                    onConsumeLaunchAction()
                    closeAllModuleOverlays()
                    selectedTab = AppTab.ASISTEN
                    val micGranted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (micGranted) {
                        asistenViewModel.startCallMode()
                    } else {
                        callAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            }
        }

        LaunchedEffect(asistenState.kronikBannerMessage) {
            val msg = asistenState.kronikBannerMessage ?: return@LaunchedEffect
            asistenViewModel.dismissKronikBanner()
            when {
                msg.startsWith("Kronik:") -> toastController.action(msg, "Lihat", onAction = { closeAllModuleOverlays(); showKronik = true })
                msg.startsWith("LinkKu:") -> toastController.action(msg, "Lihat", onAction = { closeAllModuleOverlays(); showLinkku = true })
                msg.startsWith("CuciMoney+:") -> toastController.action(msg, "Lihat", onAction = { closeAllModuleOverlays(); showCuciMoney = true })
                msg.startsWith("IdeKu:") -> toastController.action(msg, "Lihat", onAction = { closeAllModuleOverlays(); showIdeku = true })
                msg.startsWith("Daily OS:") -> toastController.action(msg, "Lihat", onAction = { closeAllModuleOverlays(); showDailyOs = true })
                msg.startsWith("KontenKu:") -> toastController.action(msg, "Lihat", onAction = { closeAllModuleOverlays(); showKontenKu = true })
                msg.startsWith("Kostum · ") -> toastController.compactSuccess(msg)
                com.ecosystemku.assistant.data.audio.TtsHttpHelpers.isCloudTtsErrorBanner(msg) -> {
                    toastController.warning(msg)
                }
                else -> toastController.success(msg)
            }
        }

        LaunchedEffect(asistenState.errorMessage) {
            val err = asistenState.errorMessage ?: return@LaunchedEffect
            asistenViewModel.dismissError()
            if (err.contains("LLM belum diatur", ignoreCase = true)) {
                showLlmSetupAlert = true
            } else {
                toastController.warning(
                    message = err,
                    actionLabel = "Setelan",
                    onAction = {
                        closeAllModuleOverlays()
                        selectedTab = AppTab.SETELAN
                    },
                    durationMs = 8000L
                )
            }
        }

        LaunchedEffect(asistenViewModel) {
            asistenViewModel.deviceEvents.collect { event ->
                when (event) {
                    is DeviceActionEvent.RequestPermission -> {
                        pendingPermissionLabel = event.reasonLabel
                        devicePermLauncher.launch(event.permission)
                    }
                    is DeviceActionEvent.PlayLocalMusic -> {
                        asistenViewModel.playLocalMusicByQuery(event.query)
                    }
                    is DeviceActionEvent.PlayAmbient -> {
                        asistenViewModel.executeAmbientCommand(event.query, event.durationMinutes)
                    }
                    DeviceActionEvent.StopAmbient -> {
                        asistenViewModel.stopAmbientPlayback()
                    }
                    is DeviceActionEvent.SetStageCostume -> {
                        asistenViewModel.executeStageCostumeCommand(event.query)
                    }
                    is DeviceActionEvent.SetStageParticle -> {
                        asistenViewModel.executeStageParticleCommand(event.effectQuery, event.densityQuery)
                    }
                    is DeviceActionEvent.SetStageHidden -> {
                        asistenViewModel.setStageHidden(event.hidden)
                    }
                    is DeviceActionEvent.ControlMedia -> {
                        asistenViewModel.handleMediaControlCommand(event.command)
                    }
                    is DeviceActionEvent.EndCall -> {
                        asistenViewModel.scheduleEndCallAfterSpeech()
                    }
                    else -> {
                        val err = AndroidDeviceBridge.executeAction(context, event)
                        if (!err.isNullOrBlank()) {
                            asistenViewModel.showBannerMessage(err)
                        }
                    }
                }
            }
        }

        LaunchedEffect(asistenState.pendingOpenApp) {
            when (asistenState.pendingOpenApp) {
                "kronik" -> {
                    closeAllModuleOverlays()
                    showKronik = true
                    asistenViewModel.consumeOpenApp()
                }
                "linkku" -> {
                    closeAllModuleOverlays()
                    showLinkku = true
                    asistenViewModel.consumeOpenApp()
                }
                "cucimoney" -> {
                    closeAllModuleOverlays()
                    showCuciMoney = true
                    asistenViewModel.consumeOpenApp()
                }
                "ideku" -> {
                    closeAllModuleOverlays()
                    showIdeku = true
                    asistenViewModel.consumeOpenApp()
                }
                "dailyos" -> {
                    closeAllModuleOverlays()
                    showDailyOs = true
                    asistenViewModel.consumeOpenApp()
                }
                "kontenku" -> {
                    closeAllModuleOverlays()
                    showKontenKu = true
                    asistenViewModel.consumeOpenApp()
                }
            }
        }

        CompositionLocalProvider(LocalRemToast provides toastController) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DominantBg)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Pertahankan instance AsistenScreen (termasuk WebView Live2D) agar tidak reload saat pindah tab
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    AsistenTabHost(
                        asistenState = asistenState,
                        listeningState = listeningState,
                        asistenViewModel = asistenViewModel,
                        onOpenSettings = {
                            closeAllModuleOverlays()
                            selectedTab = AppTab.SETELAN
                        },
                        onOpenModule = { route ->
                            closeAllModuleOverlays()
                            when (route) {
                                "kronik" -> showKronik = true
                                "linkku" -> showLinkku = true
                                "cucimoney" -> showCuciMoney = true
                                "ideku" -> showIdeku = true
                                "dailyos" -> showDailyOs = true
                                "kontenku" -> showKontenKu = true
                                "kg" -> showKnowledgeGraph = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (selectedTab == AppTab.ASISTEN) 1f else 0f)
                            .focusProperties { canFocus = isAsistenActive }
                    )

                    if (selectedTab == AppTab.APPS) {
                        val kronikWindow by asistenViewModel.kronikWindowState.collectAsStateWithLifecycle()
                        val linkkuState by asistenViewModel.linkkuState.collectAsStateWithLifecycle()
                        val cuciMoneyState by asistenViewModel.cuciMoneyState.collectAsStateWithLifecycle()
                        val idekuState by asistenViewModel.idekuState.collectAsStateWithLifecycle()
                        val dailyOsState by asistenViewModel.dailyOsState.collectAsStateWithLifecycle()
                        val kontenKuState by asistenViewModel.kontenKuState.collectAsStateWithLifecycle()
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(2f)
                                .background(DominantBg)
                                .clickable(interactionSource = blockerInteraction, indication = null) {}
                        ) {
                            AppsHubScreen(
                                profileName = asistenState.profileName,
                                kronikEntries = kronikWindow.entries,
                                kronikTotalCount = kronikWindow.totalPages,
                                linkkuLinks = linkkuState.links,
                                cuciMoneyState = cuciMoneyState,
                                idekuState = idekuState,
                                dailyOsState = dailyOsState,
                                kontenKuState = kontenKuState,
                                onOpenKronik = { showKronik = true },
                                onOpenLinkku = { showLinkku = true },
                                onOpenCuciMoney = { showCuciMoney = true },
                                onOpenIdeku = { showIdeku = true },
                                onOpenDailyOs = { showDailyOs = true },
                                onOpenHesych = { showHesych = true },
                                onOpenKontenKu = { showKontenKu = true },
                                onToggleCuciVisibility = cuciMoneyActions.onToggleVisibility,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else if (selectedTab == AppTab.SETELAN) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(2f)
                                .background(DominantBg)
                                .clickable(interactionSource = blockerInteraction, indication = null) {}
                        ) {
                            SetelanTabHost(
                                asistenState = asistenState,
                                asistenViewModel = asistenViewModel,
                                onOpenKnowledgeGraph = { showKnowledgeGraph = true },
                                onStartSkillCreator = {
                                    selectedTab = AppTab.ASISTEN
                                    asistenViewModel.startSkillCreatorSession()
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                // Saat keyboard tampil, bottom nav disembunyikan: imePadding di AsistenScreen sudah
                // menghitung tinggi keyboard penuh dari dasar layar, jadi jika bottom nav tetap
                // ada, tingginya terhitung dua kali dan bar chat melayang jauh di atas keyboard.
                if (!imeVisible && !asistenState.isCallModeActive) {
                    EcosystemBottomNavBar(
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it },
                        onAsistenDoubleTap = asistenViewModel::toggleChatOpen
                    )
                }
            }

        if (asistenState.isCallModeActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(30f)
                    .background(DominantBg)
                    .clickable(interactionSource = blockerInteraction, indication = null) {}
            ) {
                RemCallScreen(
                    uiState = asistenState,
                    mouthLevelFlow = asistenViewModel.mouthLevel,
                    listeningStateFlow = asistenViewModel.callListeningState,
                    streamingTextFlow = asistenViewModel.streamingText,
                    thinkingStatusFlow = asistenViewModel.thinkingStatus,
                    onToggleHandsFreeBargeIn = asistenViewModel::toggleCallHandsFreeBargeIn,
                    onFlushPendingTurn = asistenViewModel::flushCallPendingTurnNow,
                    onToggleMicMute = asistenViewModel::toggleCallMicMute,
                    onToggleSpeaker = asistenViewModel::toggleCallSpeaker,
                    onBargeIn = asistenViewModel::bargeInCall,
                    onEndCall = asistenViewModel::endCallMode,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (asistenState.showListeningPlayer && listeningState.isActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(32f)
                    .background(DominantBg)
                    .clickable(interactionSource = blockerInteraction, indication = null) {}
            ) {
                ListeningPlayerSheet(
                    state = listeningState,
                    onMinimize = asistenViewModel::minimizeListeningPlayer,
                    onTogglePlayPause = asistenViewModel::toggleListeningPlayPause,
                    onPreviousSection = asistenViewModel::previousListeningSection,
                    onNextSection = asistenViewModel::nextListeningSection,
                    onStepSentence = asistenViewModel::stepListeningSentence,
                    onSeekFraction = asistenViewModel::seekListeningFraction,
                    onSelectSection = asistenViewModel::seekListeningSection,
                    onCycleSpeed = asistenViewModel::cycleListeningSpeed,
                    onSelectSleepTimer = asistenViewModel::selectListeningSleepTimer,
                    onDeleteDocument = asistenViewModel::deleteListeningDocument,
                    onOpenSettings = {
                        asistenViewModel.minimizeListeningPlayer()
                        closeAllModuleOverlays()
                        selectedTab = AppTab.SETELAN
                    },
                    onToggleShuffle = asistenViewModel::toggleMusicShuffle,
                    onCycleRepeatMode = asistenViewModel::cycleMusicRepeatMode,
                    onOpenMusicLibrary = asistenViewModel::openMusicPickerSheet,
                    onStopAndClose = asistenViewModel::stopAndDismissListeningPlayer,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (showKronik) {
            val kronikWindow by asistenViewModel.kronikWindowState.collectAsStateWithLifecycle()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(10f)
                    .background(DominantBg)
                    .clickable(interactionSource = blockerInteraction, indication = null) {}
            ) {
                KronikScreen(
                    windowState = kronikWindow,
                    actions = kronikActions,
                    onClose = { showKronik = false },
                    onLoadMoreQuarters = asistenViewModel::loadMoreKronikQuarters,
                    modifier = Modifier.fillMaxSize(),
                    defaultOwnerName = asistenState.profileName
                )
            }
        }

        if (showLinkku) {
            val linkkuState by asistenViewModel.linkkuState.collectAsStateWithLifecycle()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(11f)
                    .background(DominantBg)
                    .clickable(interactionSource = blockerInteraction, indication = null) {}
            ) {
                LinkkuScreen(
                    uiState = linkkuState,
                    actions = linkkuActions,
                    onClose = { showLinkku = false },
                    onSaveToHookBank = asistenViewModel::saveLinkkuToHookBank,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (showCuciMoney) {
            val cuciMoneyState by asistenViewModel.cuciMoneyState.collectAsStateWithLifecycle()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(12f)
                    .background(DominantBg)
                    .clickable(interactionSource = blockerInteraction, indication = null) {}
            ) {
                CuciMoneyScreen(
                    uiState = cuciMoneyState,
                    actions = cuciMoneyActions,
                    onBack = { showCuciMoney = false },
                    onOpenStressTest = { mode, scenario -> activeStressTestSeed = mode to scenario }
                )
            }
        }

        if (showIdeku) {
            val idekuState by asistenViewModel.idekuState.collectAsStateWithLifecycle()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(13f)
                    .background(DominantBg)
                    .clickable(interactionSource = blockerInteraction, indication = null) {}
            ) {
                IdekuScreen(
                    uiState = idekuState,
                    actions = idekuActions,
                    onClose = { showIdeku = false },
                    onPromoteToKontenKu = asistenViewModel::promoteIdekuToKontenKu,
                    onOpenStressTest = { mode, scenario -> activeStressTestSeed = mode to scenario },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (showDailyOs) {
            val dailyOsState by asistenViewModel.dailyOsState.collectAsStateWithLifecycle()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(14f)
                    .background(DominantBg)
                    .clickable(interactionSource = blockerInteraction, indication = null) {}
            ) {
                DailyOsScreen(
                    uiState = dailyOsState,
                    actions = dailyOsActions,
                    onClose = { showDailyOs = false },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (showHesych) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(14.5f)
                    .background(DominantBg)
                    .clickable(interactionSource = blockerInteraction, indication = null) {}
            ) {
                HesychScreen(
                    viewModel = hesychViewModel,
                    onClose = { showHesych = false },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (showKontenKu) {
            val kontenKuState by asistenViewModel.kontenKuState.collectAsStateWithLifecycle()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(14.8f)
                    .background(DominantBg)
                    .clickable(interactionSource = blockerInteraction, indication = null) {}
            ) {
                KontenKuScreen(
                    uiState = kontenKuState,
                    actions = wrappedKontenKuActions,
                    onClose = { showKontenKu = false },
                    profileName = asistenState.profileName,
                    voiceAutoSendEnabled = asistenState.voiceAutoSendEnabled,
                    onToggleVoiceAutoSend = asistenViewModel::setVoiceAutoSendEnabled,
                    onGenerateHookVariations = asistenViewModel::generateKontenHookVariations,
                    onRepurposeContent = asistenViewModel::repurposeKontenContent,
                    onPlanWeeklySchedule = asistenViewModel::planKontenWeeklySchedule,
                    onSuggestPillars = asistenViewModel::suggestKontenPillars,
                    onOpenStressTest = { mode, scenario -> activeStressTestSeed = mode to scenario },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (showKnowledgeGraph) {
            BackHandler(enabled = true) { showKnowledgeGraph = false }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(15f)
                    .background(DominantBg)
                    .clickable(interactionSource = blockerInteraction, indication = null) {}
            ) {
                KnowledgeGraphScreen(
                    profileName = asistenState.profileName,
                    nodes = asistenState.kgNodes,
                    edges = asistenState.kgEdges,
                    isSyncing = asistenState.isSyncingKg,
                    onEnsureSyncedOnce = asistenViewModel::ensureKgSyncedOnce,
                    onSyncSignals = { asistenViewModel.syncKnowledgeGraphSignals(silent = false) },
                    onStartKenaliAku = {
                        showKnowledgeGraph = false
                        selectedTab = AppTab.ASISTEN
                        asistenViewModel.startKenaliAkuSession()
                    },
                    onAddManualEdge = asistenViewModel::addManualKgEdge,
                    onMarkEdgeHistorical = asistenViewModel::markKgEdgeHistorical,
                    onUpdateNode = asistenViewModel::updateKgNode,
                    onDeleteNode = asistenViewModel::deleteKgNode,
                    onDeleteEdge = asistenViewModel::deleteKgEdge,
                    onClearGraph = asistenViewModel::clearKnowledgeGraph,
                    onExportDigitalTwinJson = asistenViewModel::buildDigitalTwinJson,
                    onValidateNodeCorrect = asistenViewModel::validateKgNodeCorrect,
                    onValidateNodeWrong = asistenViewModel::validateKgNodeWrong,
                    onReplaceNodeEvolution = asistenViewModel::replaceKgNodeEvolution,
                    onMergeNodes = asistenViewModel::mergeKgNodes,
                    onCompactOldNodes = asistenViewModel::compactOldKgNodes,
                    onRunOfflineSimilarity = asistenViewModel::runOfflineSimilarityBenchmark,
                    onRunLiveSimilarity = asistenViewModel::runLiveSimilarityBenchmark,
                    lastSimilarityLabel = asistenState.lastSimilarityScoreLabel,
                    onShowBanner = asistenViewModel::showBannerMessage,
                    onClose = { showKnowledgeGraph = false },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        activeStressTestSeed?.let { (stressMode, stressScenario) ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(16f)
            ) {
                com.ecosystemku.assistant.ui.components.StressTestPreviewSheet(
                    initialScenario = stressScenario,
                    mode = stressMode,
                    snapshotProvider = { asistenViewModel.buildStressTestSnapshot() },
                    onDiscussWithRem = { report, activeScenario ->
                        if (asistenViewModel.uiState.value.isThinking) {
                            toastController.warning("Tunggu Rem selesai menjawab dulu sebelum membuka sesi baru")
                        } else if (asistenViewModel.startStressTestHandoffSession(report, activeScenario)) {
                            activeStressTestSeed = null
                            closeAllModuleOverlays()
                            selectedTab = AppTab.ASISTEN
                        }
                    },
                    onDismiss = { activeStressTestSeed = null }
                )
            }
        }

            RemToastHost(
                controller = toastController,
                modifier = Modifier.zIndex(50f)
            )
        }

        if (showLlmSetupAlert) {
            RemAlertDialog(
                title = "API Belum Diatur",
                description = "${asistenState.profileName}, atur Base URL, Model, & API Key LLM di Setelan dulu agar Rem bisa menjawab.",
                confirmText = "Buka Setelan",
                dismissText = "Nanti",
                tone = RemAlertTone.INFO,
                badgeIcon = Icons.Outlined.Settings,
                onConfirm = {
                    showLlmSetupAlert = false
                    closeAllModuleOverlays()
                    selectedTab = AppTab.SETELAN
                },
                onDismiss = { showLlmSetupAlert = false }
            )
        }
        }
    }
}

@Composable
private fun AsistenTabHost(
    asistenState: AsistenUiState,
    listeningState: com.ecosystemku.assistant.data.audio.ListeningPlayerState,
    asistenViewModel: AsistenViewModel,
    onOpenSettings: () -> Unit,
    onOpenModule: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    AsistenScreen(
        uiState = asistenState,
        stageController = asistenViewModel.stageController,
        inputTextFlow = asistenViewModel.inputText,
        streamingTextFlow = asistenViewModel.streamingText,
        thinkingStatusFlow = asistenViewModel.thinkingStatus,
        idleBubbleTextFlow = asistenViewModel.idleBubbleText,
        onInputChanged = asistenViewModel::onInputChanged,
        onSend = asistenViewModel::sendMessage,
        onAddImageUris = asistenViewModel::addPendingImageUris,
        onAddDocumentUris = asistenViewModel::addPendingDocumentUris,
        onRemovePendingAttachment = asistenViewModel::removePendingAttachment,
        onCancelGeneration = asistenViewModel::cancelGeneration,
        onStageDragDelta = asistenViewModel::onStageDragDelta,
        onToggleStageHidden = asistenViewModel::toggleStageHidden,
        onDismissError = asistenViewModel::dismissError,
        onDismissLastError = asistenViewModel::dismissLastErrorDetail,
        onOpenSettings = onOpenSettings,
        onDismissKronikBanner = asistenViewModel::dismissKronikBanner,
        onRetryModel = asistenViewModel::retryModel,
        onToggleMute = asistenViewModel::toggleMute,
        onToggleVoiceClipMute = asistenViewModel::toggleVoiceClipMute,
        onToggleVoiceAutoSend = asistenViewModel::setVoiceAutoSendEnabled,
        onClearChat = asistenViewModel::clearChatHistoryOnly,
        onSelectChoices = asistenViewModel::selectMessageChoices,
        onNewChatSession = asistenViewModel::startNewChatSession,
        onStartTemporaryChat = asistenViewModel::startTemporaryChatSession,
        onExitTemporaryChat = asistenViewModel::exitTemporaryChatSession,
        onSwitchChatSession = asistenViewModel::switchChatSession,
        onRenameChatSession = asistenViewModel::renameChatSession,
        onDeleteChatSession = asistenViewModel::deleteChatSession,
        onDeleteMessage = asistenViewModel::deleteSingleMessage,
        onRegenerateMessage = asistenViewModel::regenerateAssistantMessage,
        onStartCall = asistenViewModel::startCallMode,
        onDetachActiveSkill = asistenViewModel::detachActiveSkillFromSession,
        onTogglePinSkill = asistenViewModel::togglePinSkillInSession,
        onSetReasoningEffortPreset = asistenViewModel::setReasoningEffortPreset,
        onOpenModule = onOpenModule,
        onUndoActionReceipt = asistenViewModel::undoActionReceipt,
        listeningState = listeningState,
        onOpenListeningPlayer = asistenViewModel::openListeningPlayer,
        onToggleListeningPlayPause = asistenViewModel::toggleListeningPlayPause,
        onNextListeningTrack = asistenViewModel::nextListeningSection,
        onHideListeningMiniBar = asistenViewModel::hideListeningMiniBarTemporarily,
        onShowListeningMiniBar = asistenViewModel::showListeningMiniBar,
        onStopListeningPlayer = asistenViewModel::stopAndDismissListeningPlayer,
        onListenDocument = asistenViewModel::startListeningBook,
        onConsumeListeningPickerRequest = asistenViewModel::consumeListeningDocumentPickerRequest,
        onCancelPendingListeningUpload = asistenViewModel::cancelPendingListeningUpload,
        onDismissMusicLibrary = asistenViewModel::dismissMusicPickerSheet,
        onPickMusicFolder = asistenViewModel::onMusicFolderPicked,
        onRefreshMusicLibrary = asistenViewModel::refreshMusicLibrary,
        onUnlinkMusicFolder = asistenViewModel::unlinkMusicFolder,
        onPlayMusicTrack = asistenViewModel::playTrackFromLibrary,
        onPlayMusicUris = asistenViewModel::playPickedAudioUris,
        onToggleAmbientPlaying = asistenViewModel::toggleAmbientPlaying,
        onSetAmbientChannelVolume = asistenViewModel::setAmbientChannelVolume,
        onApplyAmbientPreset = asistenViewModel::applyAmbientPreset,
        onSaveCustomAmbientMix = asistenViewModel::saveCustomAmbientMix,
        onDeleteCustomAmbientMix = asistenViewModel::deleteCustomAmbientMix,
        onSetAmbientTimerMinutes = asistenViewModel::setAmbientTimerMinutes,
        onResetAmbientVolumes = asistenViewModel::resetAmbientVolumes,
        onImportCustomAmbientMusic = asistenViewModel::importCustomAmbientMusic,
        onClearCustomAmbientMusic = asistenViewModel::clearCustomAmbientMusic,
        modifier = modifier
    )
}

@Composable
private fun SetelanTabHost(
    asistenState: AsistenUiState,
    asistenViewModel: AsistenViewModel,
    onOpenKnowledgeGraph: () -> Unit,
    onStartSkillCreator: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dailyOsNotifTimes by asistenViewModel.dailyOsNotifTimes.collectAsStateWithLifecycle()
    SetelanScreen(
        profileName = asistenState.profileName,
        lastBackupLabel = asistenState.lastBackupLabel,
        themeMode = asistenState.themeMode,
        remCostume = asistenState.remCostume,
        availableCostumes = asistenState.availableCostumes,
        isImportingCostume = asistenState.isImportingCostume,
        describingCostumeId = asistenState.describingCostumeId,
        includeCostumesInManualBackup = asistenState.includeCostumesInManualBackup,
        includeCostumesInCloudBackup = asistenState.includeCostumesInCloudBackup,
        stageWallpaperFile = asistenState.stageWallpaperFile,
        stageWallpaperDim = asistenState.stageWallpaperDim,
        stageSchedule = asistenState.stageSchedule,
        activeScheduleSlotId = asistenState.activeScheduleSlotId,
        stageParticleEffect = asistenState.stageParticleEffect,
        stageParticleDensity = asistenState.stageParticleDensity,
        ambientState = asistenState.ambientState,
        aiConfig = asistenState.aiConfig,
        apiConnectionOk = asistenState.apiConnectionOk,
        apiConnectionLabel = asistenState.apiConnectionLabel,
        isTestingApi = asistenState.isTestingApi,
        toolCallMode = asistenState.toolCallMode,
        maxTokensPreset = asistenState.maxTokensPreset,
        ttsEngineMode = asistenState.ttsEngineMode,
        inspectedTtsProvider = asistenState.inspectedTtsProvider,
        isTestingTts = asistenState.isTestingTts,
        ttsStatusOk = asistenState.ttsStatusOk,
        ttsStatusMessage = asistenState.ttsStatusMessage,
        localPiperStatus = asistenState.localPiperStatus,
        isImportingLocalPiper = asistenState.isImportingLocalPiper,
        localPiperError = asistenState.localPiperError,
        localPiperTestStatusOk = asistenState.localPiperTestStatusOk,
        localPiperTestMessage = asistenState.localPiperTestMessage,
        notifHabitEnabled = asistenState.notifHabitEnabled,
        notifTodoEnabled = asistenState.notifTodoEnabled,
        notifHabitTime = dailyOsNotifTimes.first,
        notifTodoTime = dailyOsNotifTimes.second,
        proactiveNotifEnabled = asistenState.proactiveNotifEnabled,
        proactiveFinanceEnabled = asistenState.proactiveFinanceEnabled,
        proactiveHabitsEnabled = asistenState.proactiveHabitsEnabled,
        proactiveReflectionEnabled = asistenState.proactiveReflectionEnabled,
        proactiveIdeasEnabled = asistenState.proactiveIdeasEnabled,
        proactiveCalendarEnabled = asistenState.proactiveCalendarEnabled,
        proactiveQuietStart = asistenState.proactiveQuietStart,
        proactiveQuietEnd = asistenState.proactiveQuietEnd,
        memories = asistenState.memories,
        summaries = asistenState.summaries,
        memoryProfile = asistenState.memoryProfile,
        isSynthesizingMemoryProfile = asistenState.isSynthesizingMemoryProfile,
        autoLearnMemory = asistenState.autoLearnMemory,
        isLearningMemory = asistenState.isLearningMemory,
        kgNodeCount = asistenState.kgNodes.size,
        kgEdgeCount = asistenState.kgEdges.size,
        kgMicroQuestionsEnabled = asistenState.kgMicroQuestionsEnabled,
        skillsEnabled = asistenState.skillsEnabled,
        skills = asistenState.skills,
        skillReferencesBySkillId = asistenState.skillReferencesBySkillId,
        linkedSkillFolderName = asistenState.linkedSkillFolderName,
        lastSkillSyncLabel = asistenState.lastSkillSyncLabel,
        isSyncingSkills = asistenState.isSyncingSkills,
        kgWeeklyReflectionEnabled = asistenState.kgWeeklyReflectionEnabled,
        kgWeeklyReflectionDay = asistenState.kgWeeklyReflectionDay,
        kgWeeklyReflectionTime = asistenState.kgWeeklyReflectionTime,
        deviceLocationOptIn = asistenState.deviceLocationOptIn,
        twsAssistDirectCallEnabled = asistenState.twsAssistDirectCallEnabled,
        callBackgroundEnabled = asistenState.callBackgroundEnabled,
        callTwsMicMode = asistenState.callTwsMicMode,
        callSttMode = asistenState.callSttMode,
        onUpdateProfileName = asistenViewModel::setProfileName,
        onSetThemeMode = asistenViewModel::setThemeMode,
        onSetRemCostume = asistenViewModel::setRemCostume,
        onImportCostumeZip = asistenViewModel::importCostumeZip,
        onRenameCostume = asistenViewModel::renameCostume,
        onUpdateCostumeDescription = asistenViewModel::updateCostumeDescription,
        onAnalyzeCostume = asistenViewModel::analyzeCostumeDescription,
        onDeleteCostume = asistenViewModel::deleteCostume,
        onSetIncludeCostumesInManualBackup = asistenViewModel::setIncludeCostumesInManualBackup,
        onSetIncludeCostumesInCloudBackup = asistenViewModel::setIncludeCostumesInCloudBackup,
        onPickStageWallpaper = asistenViewModel::setStageWallpaper,
        onChangeStageWallpaperDim = asistenViewModel::setStageWallpaperDim,
        onResetStageWallpaper = asistenViewModel::clearStageWallpaper,
        onToggleWallpaperSchedule = asistenViewModel::setWallpaperScheduleEnabled,
        onToggleCostumeSchedule = asistenViewModel::setCostumeScheduleEnabled,
        onSetStageScheduleSlotTime = asistenViewModel::setStageScheduleSlotTime,
        onSetStageScheduleSlotWallpaper = asistenViewModel::setStageScheduleSlotWallpaper,
        onClearStageScheduleSlotWallpaper = asistenViewModel::clearStageScheduleSlotWallpaper,
        onSetStageScheduleSlotCostume = asistenViewModel::setStageScheduleSlotCostume,
        onSetStageParticleEffect = asistenViewModel::setStageParticleEffect,
        onSetStageParticleDensity = asistenViewModel::setStageParticleDensity,
        onToggleParticleSchedule = asistenViewModel::setParticleScheduleEnabled,
        onSetStageScheduleSlotParticle = asistenViewModel::setStageScheduleSlotParticle,
        onToggleAmbientPlaying = asistenViewModel::toggleAmbientPlaying,
        onSetAmbientChannelVolume = asistenViewModel::setAmbientChannelVolume,
        onApplyAmbientPreset = asistenViewModel::applyAmbientPreset,
        onSaveCustomAmbientMix = asistenViewModel::saveCustomAmbientMix,
        onDeleteCustomAmbientMix = asistenViewModel::deleteCustomAmbientMix,
        onSetAmbientTimerMinutes = asistenViewModel::setAmbientTimerMinutes,
        onResetAmbientVolumes = asistenViewModel::resetAmbientVolumes,
        onImportCustomAmbientMusic = asistenViewModel::importCustomAmbientMusic,
        onClearCustomAmbientMusic = asistenViewModel::clearCustomAmbientMusic,
        onGetAiConfigValue = asistenViewModel::getAiConfigValue,
        onSaveAiConfigValue = asistenViewModel::saveAiConfigValue,
        onTestApiConnection = asistenViewModel::testApiConnection,
        onSetToolCallMode = asistenViewModel::setToolCallMode,
        onSetMaxTokensPreset = asistenViewModel::setMaxTokensPreset,
        onSetTtsEngineMode = asistenViewModel::setTtsEngineMode,
        onSelectInspectedTtsProvider = asistenViewModel::selectInspectedTtsProvider,
        onGetTtsFieldValue = asistenViewModel::getTtsFieldValue,
        onSaveTtsFieldValue = asistenViewModel::saveTtsFieldValue,
        onTestCloudTtsVoice = asistenViewModel::testCloudTtsVoice,
        onImportLocalPiperZip = asistenViewModel::importLocalPiperModel,
        onDeleteLocalPiperModel = asistenViewModel::deleteLocalPiperModel,
        onTestLocalPiperVoice = asistenViewModel::testLocalPiperVoice,
        onTestLocalPiperBilingualVoice = asistenViewModel::testLocalPiperBilingualVoice,
        onSetNotifHabitEnabled = asistenViewModel::setNotifHabitEnabled,
        onSetNotifTodoEnabled = asistenViewModel::setNotifTodoEnabled,
        onSetNotifTimes = asistenViewModel::setNotifTimes,
        onTestNotification = asistenViewModel::triggerTestNotification,
        onSetProactiveNotifEnabled = asistenViewModel::setProactiveNotifEnabled,
        onSetProactiveCategoryEnabled = asistenViewModel::setProactiveCategoryEnabled,
        onSetProactiveQuietHours = asistenViewModel::setProactiveQuietHours,
        onTestProactiveCheck = asistenViewModel::triggerProactiveCheckNow,
        onToggleAutoLearn = asistenViewModel::setAutoLearnMemory,
        onOpenKnowledgeGraph = onOpenKnowledgeGraph,
        onToggleKgMicroQuestions = asistenViewModel::setKgMicroQuestionsEnabled,
        onToggleSkillsEnabled = asistenViewModel::setSkillsEnabled,
        onPickSkillFolder = asistenViewModel::linkSkillFolder,
        onSyncSkillsNow = asistenViewModel::syncExternalSkillsNow,
        onUnlinkSkillFolder = asistenViewModel::unlinkSkillFolder,
        onStartSkillCreator = onStartSkillCreator,
        onToggleSingleSkill = asistenViewModel::toggleSkillEnabled,
        onSaveManualSkill = asistenViewModel::saveManualSkill,
        onForkSkillToInternal = asistenViewModel::forkSkillToInternal,
        onDeleteInternalSkill = asistenViewModel::deleteInternalSkill,
        onSaveInternalReference = asistenViewModel::saveInternalReferenceFile,
        onDeleteInternalReference = asistenViewModel::deleteInternalReferenceFile,
        onParseMarkdownCandidate = asistenViewModel::parseMarkdownImportCandidate,
        onImportNewSkillFromCandidate = asistenViewModel::importNewSkillFromCandidate,
        onImportReferenceFromCandidate = asistenViewModel::importReferenceFromCandidate,
        onToggleKgWeeklyReflection = asistenViewModel::setKgWeeklyReflectionEnabled,
        onSetKgWeeklyReflectionSchedule = asistenViewModel::setKgWeeklyReflectionSchedule,
        onSetDeviceLocationOptIn = asistenViewModel::setDeviceLocationOptIn,
        onSetTwsAssistDirectCallEnabled = asistenViewModel::setTwsAssistDirectCallEnabled,
        onSetCallBackgroundEnabled = asistenViewModel::setCallBackgroundEnabled,
        onSetCallTwsMicMode = asistenViewModel::setCallTwsMicMode,
        onSetCallSttMode = asistenViewModel::setCallSttMode,
        onAddManualMemory = asistenViewModel::addManualMemory,
        onEditMemory = asistenViewModel::editMemory,
        onSetMemoryDeprecated = asistenViewModel::setMemoryDeprecated,
        onDeleteMemory = asistenViewModel::deleteMemory,
        onDeleteSummary = asistenViewModel::deleteSummary,
        onCleanupNoisyMemories = asistenViewModel::cleanupNoisyMemories,
        onClearMemories = asistenViewModel::clearAllMemories,
        onRefreshMemoryProfile = { asistenViewModel.refreshMemoryProfile(force = true) },
        onSaveMemoryProfileSection = asistenViewModel::saveMemoryProfileSection,
        onDeleteMemoryProfileSection = asistenViewModel::deleteMemoryProfileSection,
        onClearMemoryProfile = { asistenViewModel.clearMemoryProfile(showBanner = true) },
        onExportZip = asistenViewModel::buildEcosystemZipBytes,
        onImportZip = asistenViewModel::importEcosystemZipBytes,
        cloudState = asistenState.cloudState,
        onConnectCloud = asistenViewModel::connectGoogleDrive,
        onHandleCloudAuthIntent = asistenViewModel::handleGoogleDriveAuthIntent,
        onDisconnectCloud = asistenViewModel::disconnectGoogleDrive,
        onRefreshCloudInfo = asistenViewModel::refreshCloudRemoteInfo,
        onCloudBackupNow = asistenViewModel::backupToCloudNow,
        onPrepareCloudRestore = asistenViewModel::prepareCloudRestore,
        onDecryptCloudBytes = asistenViewModel::decryptCloudBytesWithPassphrase,
        onSetCloudAutoSchedule = asistenViewModel::setCloudAutoSchedule,
        onSetCloudPassphrase = asistenViewModel::setCloudPassphrase,
        onShowBanner = asistenViewModel::showBannerMessage,
        onResetKronik = asistenViewModel::resetKronikData,
        onResetLinkku = asistenViewModel::resetLinkkuData,
        onResetCuciMoney = asistenViewModel::resetCuciMoneyData,
        onResetIdeku = asistenViewModel::resetIdekuData,
        onResetDailyOs = asistenViewModel::resetDailyOsData,
        onResetAssistantData = asistenViewModel::resetAssistantData,
        onResetAllData = asistenViewModel::resetAllEcosystemData,
        modifier = modifier
    )
}

