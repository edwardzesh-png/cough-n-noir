package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.cloud.CloudSyncUiState
import com.example.cloud.CloudSyncViewModel
import com.example.cloud.attemptAutoSignIn
import com.example.cloud.authStateFlow
import com.example.core.AppStringsProvider
import com.example.core.AutoPenGraph
import com.example.core.BackdropKind
import com.example.core.configureAppCheck
import com.example.security.BiometricAvailability
import com.example.ui.AutoPenViewModel
import com.example.ui.components.KochNoirBackdropLayer
import com.example.ui.components.ThemePickerDialog
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.CoughNoirAuthScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.KochNoirLockScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ModelsCatalogScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.AutoPenTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

object AutoPenRoutes {
    const val STUDIO = "studio"
    const val LIBRARY = "library"
    const val ASSISTANT = "assistant"
    const val SETTINGS = "settings"
    const val MODELS_INFO = "models_info"
    const val EDITOR = "editor/{noteId}"
    fun editor(noteId: Long) = "editor/$noteId"
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI/ViewModels
        configureAppCheck(this, intent)
        AutoPenGraph.init(this)
        enableEdgeToEdge()

        val sharedText = if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)
        } else null

        val sharedMediaUri: Uri? = if (intent?.action == Intent.ACTION_SEND &&
            (intent.type?.startsWith("audio/") == true || intent.type?.startsWith("video/") == true)
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
        } else null

        setContent {
            val viewModel: AutoPenViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val strings = remember(settings.uiLanguage) { AppStringsProvider.forLanguage(settings.uiLanguage) }
            val isLocked by AutoPenGraph.appLockManager.isLocked.collectAsStateWithLifecycle()
            val isDefaultPin by AutoPenGraph.appLockManager.isDefaultPin.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current
            var biometricStatus by remember {
                mutableStateOf(AutoPenGraph.appLockManager.checkBiometricAvailability(this@MainActivity))
            }
            val biometricAvailable = biometricStatus == BiometricAvailability.AVAILABLE

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        biometricStatus = AutoPenGraph.appLockManager.checkBiometricAvailability(this@MainActivity)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
            val authStateUser by remember {
                Firebase.auth.authStateFlow()
            }.collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

            LaunchedEffect(authStateUser) {
                currentUser = authStateUser
            }

            var autoSignInChecking by remember { mutableStateOf(Firebase.auth.currentUser == null) }
            LaunchedEffect(Unit) {
                AutoPenGraph.appLockManager.refreshPinStatus()
                if (Firebase.auth.currentUser == null) {
                    val user = attemptAutoSignIn(this@MainActivity)
                    if (user != null) {
                        currentUser = user
                    }
                }
                autoSignInChecking = false
            }

            val liquidGlassActive = settings.selectedBackdrop != BackdropKind.NONE
            var showThemePicker by remember { mutableStateOf(false) }

            AutoPenTheme(
                themeMode = settings.themeMode,
                designStyle = settings.designStyle,
                chromePaletteId = settings.chromePaletteId,
                dynamicColor = settings.dynamicColor,
                fontScale = settings.fontScale,
                liquidGlassActive = liquidGlassActive,
                liquidGlassOpacity = settings.liquidGlassOpacity,
                liquidGlassBlurDp = settings.liquidGlassBlurDp
            ) {
                KochNoirBackdropLayer(
                    backdrop = settings.selectedBackdrop,
                    themeMode = settings.themeMode,
                    glassOpacity = settings.liquidGlassOpacity,
                    glassBlurDp = settings.liquidGlassBlurDp
                ) {
                    val signedInUser = currentUser
                    if (signedInUser == null) {
                        CoughNoirAuthScreen(
                            autoSigningIn = autoSignInChecking,
                            onAuthSuccess = {
                                currentUser = Firebase.auth.currentUser
                            }
                        )
                    } else {
                        key(signedInUser.uid) {
                            val cloudSyncViewModel: CloudSyncViewModel = viewModel(
                                key = "cloud_sync_${signedInUser.uid}",
                                factory = viewModelFactory {
                                    initializer {
                                        CloudSyncViewModel(
                                            cloudRepo = AutoPenGraph.cloudSyncRepository,
                                            notesRepo = AutoPenGraph.notesRepository,
                                            syncManager = AutoPenGraph.notesCloudSyncManager,
                                            e2eeEngine = AutoPenGraph.e2eeEngine,
                                            secretVault = AutoPenGraph.secretVault,
                                            settingsRepo = AutoPenGraph.settings,
                                            currentUserId = signedInUser.uid
                                        )
                                    }
                                }
                            )

                            AutoPenAppShell(
                                viewModel = viewModel,
                                currentUser = signedInUser,
                                cloudSyncViewModel = cloudSyncViewModel,
                                strings = strings,
                                liquidGlassActive = liquidGlassActive,
                                onOpenThemePicker = { showThemePicker = true },
                                initialSharedText = sharedText,
                                initialSharedMediaUri = sharedMediaUri
                            )
                        }
                    }

                    if (showThemePicker) {
                        ThemePickerDialog(
                            settings = settings,
                            onSelectDesignStyle = { style -> viewModel.setDesignStyle(style, applyRecommendedMode = true) },
                            onSelectThemeMode = { viewModel.setThemeMode(it) },
                            onSelectChromePalette = { viewModel.setChromePaletteId(it) },
                            onSelectBackdrop = { viewModel.setSelectedBackdrop(it) },
                            onChangeGlassOpacity = { viewModel.setLiquidGlassOpacity(it) },
                            onChangeGlassBlurDp = { viewModel.setLiquidGlassBlurDp(it) },
                            onSelectLayoutMode = { viewModel.setHomeLayoutMode(it) },
                            onDismiss = { showThemePicker = false }
                        )
                    }

                    val showLockOverlay = settings.appLockEnabled && isLocked
                    AnimatedVisibility(
                        visible = showLockOverlay,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        KochNoirLockScreen(
                            isDefaultPin = isDefaultPin,
                            autoTriggerBiometric = settings.autoTriggerBiometric,
                            biometricAvailable = biometricAvailable,
                            biometricStatus = biometricStatus,
                            onVerifyPin = { pin -> AutoPenGraph.appLockManager.verifyPin(pin) },
                            onRequestBiometric = { onError ->
                                AutoPenGraph.appLockManager.authenticateWithBiometric(
                                    activity = this@MainActivity,
                                    onSuccess = {},
                                    onError = onError
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutoPenAppShell(
    viewModel: AutoPenViewModel,
    currentUser: FirebaseUser?,
    cloudSyncViewModel: CloudSyncViewModel?,
    strings: com.example.core.AppStrings,
    liquidGlassActive: Boolean,
    onOpenThemePicker: () -> Unit,
    initialSharedText: String?,
    initialSharedMediaUri: Uri?
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: AutoPenRoutes.STUDIO
    val snackbarHostState = remember { SnackbarHostState() }
    val toastMsg by viewModel.statusToast.collectAsStateWithLifecycle()
    val cloudSyncState: CloudSyncUiState? = cloudSyncViewModel?.uiState?.collectAsStateWithLifecycle()?.value

    LaunchedEffect(toastMsg) {
        val msg = toastMsg
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeToast()
        }
    }

    LaunchedEffect(initialSharedText, initialSharedMediaUri) {
        if (!initialSharedText.isNullOrBlank()) {
            viewModel.handleIncomingSharedText(initialSharedText) { id ->
                navController.navigate(AutoPenRoutes.editor(id))
            }
        } else if (initialSharedMediaUri != null) {
            viewModel.importAudioOrVideo(initialSharedMediaUri) { id ->
                navController.navigate(AutoPenRoutes.editor(id))
            }
        }
    }

    val navItems = listOf(
        Triple(AutoPenRoutes.STUDIO, strings.navStudio, Icons.Default.Mic),
        Triple(AutoPenRoutes.LIBRARY, strings.navLibrary, Icons.Default.FolderCopy),
        Triple(AutoPenRoutes.ASSISTANT, strings.navAssistant, Icons.Default.AutoAwesome),
        Triple(AutoPenRoutes.SETTINGS, strings.navSettings, Icons.Default.Settings)
    )
    val showTopLevelNav = currentRoute in navItems.map { it.first }
    val navBarContainer = if (liquidGlassActive) {
        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = if (liquidGlassActive) Color.Transparent else MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar(containerColor = navBarContainer) {
                        navItems.forEach { (route, label, icon) ->
                            NavigationBarItem(
                                selected = currentRoute == route,
                                onClick = {
                                    navController.navigate(route) {
                                        popUpTo(AutoPenRoutes.STUDIO) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_$route")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(containerColor = navBarContainer) {
                        navItems.forEach { (route, label, icon) ->
                            NavigationRailItem(
                                selected = currentRoute == route,
                                onClick = {
                                    navController.navigate(route) {
                                        popUpTo(AutoPenRoutes.STUDIO) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AutoPenRoutes.STUDIO,
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 900.dp)
                        .align(Alignment.CenterVertically)
                ) {
                    composable(AutoPenRoutes.STUDIO) {
                        StudioScreen(
                            viewModel = viewModel,
                            strings = strings,
                            onOpenThemePicker = onOpenThemePicker,
                            onOpenNote = { id -> navController.navigate(AutoPenRoutes.editor(id)) }
                        )
                    }
                    composable(AutoPenRoutes.LIBRARY) {
                        LibraryScreen(
                            viewModel = viewModel,
                            strings = strings,
                            cloudSyncState = cloudSyncState,
                            isSignedIn = currentUser != null,
                            onOpenCloudSettings = {
                                navController.navigate(AutoPenRoutes.SETTINGS) {
                                    popUpTo(AutoPenRoutes.STUDIO) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenNote = { id -> navController.navigate(AutoPenRoutes.editor(id)) }
                        )
                    }
                    composable(AutoPenRoutes.ASSISTANT) {
                        AssistantScreen(
                            viewModel = viewModel,
                            strings = strings,
                            onOpenNote = { id -> navController.navigate(AutoPenRoutes.editor(id)) }
                        )
                    }
                    composable(AutoPenRoutes.SETTINGS) {
                        SettingsScreen(
                            viewModel = viewModel,
                            strings = strings,
                            currentUser = currentUser,
                            cloudSyncViewModel = cloudSyncViewModel,
                            cloudSyncState = cloudSyncState,
                            onOpenThemePicker = onOpenThemePicker,
                            onOpenModelsCatalog = { navController.navigate(AutoPenRoutes.MODELS_INFO) }
                        )
                    }
                    composable(AutoPenRoutes.MODELS_INFO) {
                        ModelsCatalogScreen(
                            viewModel = viewModel,
                            strings = strings,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(
                        route = AutoPenRoutes.EDITOR,
                        arguments = listOf(navArgument("noteId") { type = NavType.LongType })
                    ) { entry ->
                        val noteId = entry.arguments?.getLong("noteId") ?: -1L
                        EditorScreen(
                            noteId = noteId,
                            viewModel = viewModel,
                            strings = strings,
                            onBack = { navController.popBackStack() },
                            onOpenNote = { id -> navController.navigate(AutoPenRoutes.editor(id)) }
                        )
                    }
                }
            }
        }
    }
}
