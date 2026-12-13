package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.i18n.EnglishStrings
import com.example.i18n.HindiStrings
import com.example.i18n.LocalAppStrings
import com.example.ui.components.AmbientMeshBackground
import com.example.ui.components.SharePizzaTopBar
import com.example.ui.navigation.AboutRoute
import com.example.ui.navigation.ActiveTransferRoute
import com.example.ui.navigation.FaqRoute
import com.example.ui.navigation.HistoryRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.NotFoundRoute
import com.example.ui.navigation.PrivacySecurityRoute
import com.example.ui.navigation.QrScannerRoute
import com.example.ui.navigation.QrSharingRoute
import com.example.ui.navigation.ReceiveFilesRoute
import com.example.ui.navigation.SendFilesRoute
import com.example.ui.navigation.TransferCompletedRoute
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.ActiveTransferScreen
import com.example.ui.screens.FaqScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NotFoundScreen
import com.example.ui.screens.PrivacySecurityScreen
import com.example.ui.screens.QrScannerScreen
import com.example.ui.screens.QrSharingScreen
import com.example.ui.screens.ReceiveFilesScreen
import com.example.ui.screens.SendFilesScreen
import com.example.ui.screens.TransferCompletedScreen
import com.example.ui.screens.TransferHistoryScreen
import com.example.ui.theme.SharePizzaTheme
import com.example.viewmodel.SharePizzaViewModel
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val viewModel: SharePizzaViewModel by viewModels()
    private val pendingIntentFlow = MutableStateFlow<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        pendingIntentFlow.value = intent

        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val pendingIntent by pendingIntentFlow.collectAsStateWithLifecycle()
            val appStrings = if (prefs.languageCode == "hi") HindiStrings else EnglishStrings

            CompositionLocalProvider(LocalAppStrings provides appStrings) {
                SharePizzaTheme(darkTheme = prefs.isDarkTheme) {
                    SharePizzaAppShell(
                        viewModel = viewModel,
                        pendingIntent = pendingIntent,
                        onIntentConsumed = { pendingIntentFlow.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingIntentFlow.value = intent
    }
}

private data class TopNavItem(
    val label: String,
    val route: Any,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun SharePizzaAppShell(
    viewModel: SharePizzaViewModel,
    pendingIntent: Intent?,
    onIntentConsumed: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val strings = LocalAppStrings.current

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val selectedFiles by viewModel.selectedFiles.collectAsStateWithLifecycle()
    val sessionConfig by viewModel.sessionConfig.collectAsStateWithLifecycle()
    val isStartingSession by viewModel.isStartingSession.collectAsStateWithLifecycle()
    val activeSession by viewModel.activeShareSession.collectAsStateWithLifecycle()
    val inspectedSession by viewModel.inspectedSession.collectAsStateWithLifecycle()
    val receiveUiState by viewModel.receiveUiState.collectAsStateWithLifecycle()
    val transferState by viewModel.transferState.collectAsStateWithLifecycle()
    val history by viewModel.transferHistory.collectAsStateWithLifecycle()
    val invalidReason by viewModel.invalidRouteReason.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    LaunchedEffect(pendingIntent) {
        if (pendingIntent != null) {
            viewModel.handleIncomingIntent(
                intent = pendingIntent,
                onOpenReceive = { navController.navigate(ReceiveFilesRoute) },
                onOpenSend = { navController.navigate(SendFilesRoute) },
                onOpenNotFound = { navController.navigate(NotFoundRoute) }
            )
            onIntentConsumed()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination

    val topLevelItems = listOf(
        TopNavItem(strings.navHome, HomeRoute, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
        TopNavItem(strings.navSend, SendFilesRoute, Icons.Filled.CloudUpload, Icons.Outlined.CloudUpload, "nav_send"),
        TopNavItem(strings.navReceive, ReceiveFilesRoute, Icons.Filled.Download, Icons.Outlined.Download, "nav_receive"),
        TopNavItem(strings.navHistory, HistoryRoute, Icons.Filled.History, Icons.Outlined.History, "nav_history"),
        TopNavItem(strings.navMore, PrivacySecurityRoute, Icons.Filled.Security, Icons.Outlined.Security, "nav_security")
    )

    val isTopLevel = currentDest == null ||
        currentDest.hasRoute<HomeRoute>() ||
        currentDest.hasRoute<SendFilesRoute>() ||
        currentDest.hasRoute<ReceiveFilesRoute>() ||
        currentDest.hasRoute<HistoryRoute>() ||
        currentDest.hasRoute<PrivacySecurityRoute>()

    val screenTitle: String? = when {
        currentDest == null || currentDest.hasRoute<HomeRoute>() -> null
        currentDest.hasRoute<SendFilesRoute>() -> strings.shareFilesCta
        currentDest.hasRoute<QrSharingRoute>() -> strings.qrSharingTitle
        currentDest.hasRoute<ReceiveFilesRoute>() -> strings.receiveTitle
        currentDest.hasRoute<QrScannerRoute>() -> strings.scanQrCta
        currentDest.hasRoute<ActiveTransferRoute>() -> strings.activeTransferTitle
        currentDest.hasRoute<TransferCompletedRoute>() -> strings.transferCompletedTitle
        currentDest.hasRoute<HistoryRoute>() -> strings.transferHistoryTitle
        currentDest.hasRoute<PrivacySecurityRoute>() -> strings.privacySecurityTitle
        currentDest.hasRoute<FaqRoute>() -> strings.faqTitle
        currentDest.hasRoute<AboutRoute>() -> strings.aboutUsTitle
        currentDest.hasRoute<NotFoundRoute>() -> "404"
        else -> null
    }

    fun navigateTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    AmbientMeshBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (useNavigationRail && isTopLevel) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                    ) {
                        topLevelItems.forEach { item ->
                            val selected = currentDest?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        androidx.compose.foundation.layout.Column(
                            modifier = Modifier.statusBarsPadding()
                        ) {
                            SharePizzaTopBar(
                                title = screenTitle,
                                showBack = !isTopLevel,
                                onBack = { navController.popBackStack() },
                                isDarkTheme = prefs.isDarkTheme,
                                languageCode = prefs.languageCode,
                                onToggleTheme = { viewModel.toggleTheme() },
                                onToggleLanguage = { viewModel.toggleLanguage() },
                                activeSessionRoomId = activeSession?.roomId,
                                onActiveSessionClick = { navController.navigate(QrSharingRoute) }
                            )
                            val firstPending = activeSession?.pendingApprovals?.firstOrNull()
                            if (firstPending != null && currentDest?.hasRoute<QrSharingRoute>() != true) {
                                com.example.ui.components.GlassCard(
                                    accentBorder = com.example.ui.theme.LocalSharePizzaColors.current.accentOrange,
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                    ) {
                                        androidx.compose.foundation.layout.Column(
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "Approve transfer to ${firstPending.deviceName}?",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Peer ${firstPending.remoteAddress} • Room ${activeSession?.roomId}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        androidx.compose.material3.TextButton(
                                            onClick = { viewModel.respondToApproval(firstPending.peerId, false) },
                                            modifier = Modifier.testTag("global_decline_peer_btn")
                                        ) {
                                            Text(
                                                strings.decline,
                                                color = com.example.ui.theme.LocalSharePizzaColors.current.dangerRose
                                            )
                                        }
                                        androidx.compose.material3.Button(
                                            onClick = { viewModel.respondToApproval(firstPending.peerId, true) },
                                            modifier = Modifier.testTag("global_approve_peer_btn")
                                        ) {
                                            Text(strings.approve)
                                        }
                                    }
                                }
                            }
                        }
                    },
                    bottomBar = {
                        if (!useNavigationRail && isTopLevel) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                            ) {
                                topLevelItems.forEach { item ->
                                    val selected = currentDest?.hasRoute(item.route::class) == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTab(item.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        },
                                        label = { Text(item.label) },
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = HomeRoute,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        composable<HomeRoute> {
                            HomeScreen(
                                selectedFiles = selectedFiles,
                                activeSession = activeSession,
                                history = history,
                                onFilesPicked = { viewModel.addSelectedUris(it) },
                                onFolderPicked = { viewModel.addFolderTree(it) },
                                onNavigateSend = { navigateTab(SendFilesRoute) },
                                onNavigateQrSession = { navController.navigate(QrSharingRoute) },
                                onNavigateReceive = { navigateTab(ReceiveFilesRoute) },
                                onNavigateQrScanner = { navController.navigate(QrScannerRoute) },
                                onNavigateHistory = { navigateTab(HistoryRoute) },
                                onNavigatePrivacy = { navigateTab(PrivacySecurityRoute) },
                                onNavigateFaq = { navController.navigate(FaqRoute) },
                                onNavigateAbout = { navController.navigate(AboutRoute) }
                            )
                        }

                        composable<SendFilesRoute> {
                            SendFilesScreen(
                                selectedFiles = selectedFiles,
                                config = sessionConfig,
                                isStartingSession = isStartingSession,
                                onAddFiles = { viewModel.addSelectedUris(it) },
                                onAddFolder = { viewModel.addFolderTree(it) },
                                onRemoveFile = { viewModel.removeSelectedFile(it) },
                                onClearFiles = { viewModel.clearSelectedFiles() },
                                onUpdateConfig = { viewModel.updateSessionConfig(it) },
                                onStartSharing = {
                                    viewModel.startSharingSession {
                                        navController.navigate(QrSharingRoute)
                                    }
                                }
                            )
                        }

                        composable<QrSharingRoute> {
                            QrSharingScreen(
                                session = activeSession,
                                onApprovePeer = { viewModel.respondToApproval(it, true) },
                                onDeclinePeer = { viewModel.respondToApproval(it, false) },
                                onStopSession = {
                                    viewModel.stopSharingSession()
                                    navController.popBackStack()
                                },
                                onOpenReceiveWithLink = { url ->
                                    viewModel.updateReceiveLinkInput(url)
                                    viewModel.inspectLink(url)
                                    navController.navigate(ReceiveFilesRoute)
                                },
                                onOpenTransferDashboard = {
                                    navController.navigate(ActiveTransferRoute)
                                },
                                onShowToast = { viewModel.postSnackbar(it) },
                                onNavigateSend = { navigateTab(SendFilesRoute) }
                            )
                        }

                        composable<ReceiveFilesRoute> {
                            ReceiveFilesScreen(
                                uiState = receiveUiState,
                                inspectedSession = inspectedSession,
                                localHostedSession = activeSession,
                                onLinkChange = { viewModel.updateReceiveLinkInput(it) },
                                onPasswordChange = { viewModel.updateReceivePasswordInput(it) },
                                onInspectLink = { link ->
                                    viewModel.inspectLink(
                                        rawLink = link,
                                        onInvalidLink = { navController.navigate(NotFoundRoute) }
                                    )
                                },
                                onOpenCameraScanner = { navController.navigate(QrScannerRoute) },
                                onAcceptTransfer = {
                                    viewModel.acceptIncomingTransfer {
                                        navController.navigate(ActiveTransferRoute)
                                    }
                                },
                                onDeclineTransfer = { viewModel.declineIncomingTransfer() },
                                onShowMessage = { viewModel.postSnackbar(it) }
                            )
                        }

                        composable<QrScannerRoute> {
                            QrScannerScreen(
                                onQrScanned = { scanned ->
                                    navController.popBackStack()
                                    viewModel.updateReceiveLinkInput(scanned)
                                    viewModel.inspectLink(
                                        rawLink = scanned,
                                        onInvalidLink = { navController.navigate(NotFoundRoute) }
                                    )
                                    navController.navigate(ReceiveFilesRoute) {
                                        launchSingleTop = true
                                    }
                                },
                                onCancel = { navController.popBackStack() }
                            )
                        }

                        composable<ActiveTransferRoute> {
                            ActiveTransferScreen(
                                transferState = transferState,
                                onPause = { viewModel.pauseTransfer() },
                                onResume = { viewModel.resumeTransfer() },
                                onCancel = { viewModel.cancelTransfer() },
                                onRetry = {
                                    viewModel.retryLastReceive {
                                        navController.navigate(ReceiveFilesRoute) {
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                onOpenCompleted = {
                                    navController.navigate(TransferCompletedRoute) {
                                        popUpTo(ActiveTransferRoute) { inclusive = true }
                                    }
                                },
                                onBackHome = { navigateTab(HomeRoute) }
                            )
                        }

                        composable<TransferCompletedRoute> {
                            TransferCompletedScreen(
                                transferState = transferState,
                                onDoneHome = {
                                    viewModel.resetTransferState()
                                    navigateTab(HomeRoute)
                                },
                                onSendMore = {
                                    viewModel.resetTransferState()
                                    navigateTab(SendFilesRoute)
                                }
                            )
                        }

                        composable<HistoryRoute> {
                            TransferHistoryScreen(
                                history = history,
                                onDeleteItem = { viewModel.deleteHistoryItem(it) },
                                onClearAll = { viewModel.clearHistory() }
                            )
                        }

                        composable<PrivacySecurityRoute> {
                            PrivacySecurityScreen(
                                preferences = prefs,
                                onUpdateDeviceName = { viewModel.updateDeviceName(it) },
                                onUpdateSignalingUrl = { viewModel.updateSignalingUrl(it) },
                                onUpdateChunkSize = { viewModel.updateDefaultChunkSize(it) },
                                onNavigateFaq = { navController.navigate(FaqRoute) },
                                onNavigateAbout = { navController.navigate(AboutRoute) },
                                onSavedFeedback = { viewModel.postSnackbar("Peer & signaling settings saved.") }
                            )
                        }

                        composable<FaqRoute> {
                            FaqScreen()
                        }

                        composable<AboutRoute> {
                            AboutScreen()
                        }

                        composable<NotFoundRoute> {
                            NotFoundScreen(
                                reason = invalidReason,
                                onBackHome = { navigateTab(HomeRoute) },
                                onScanQr = { navController.navigate(QrScannerRoute) }
                            )
                        }
                    }
                }
            }
        }
    }
}
