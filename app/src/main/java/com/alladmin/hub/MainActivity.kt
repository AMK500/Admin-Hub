package com.alladmin.hub

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.alladmin.hub.data.local.SiteEntity
import com.alladmin.hub.ui.MainViewModel
import com.alladmin.hub.ui.UpdateUiState
import com.alladmin.hub.ui.editor.SiteEditorSheet
import com.alladmin.hub.ui.home.HomeScreen
import com.alladmin.hub.ui.settings.SettingsScreen
import com.alladmin.hub.ui.theme.AdminHubTheme
import com.alladmin.hub.ui.webview.AdminWebViewScreen
import com.alladmin.hub.worker.UpdateCheckWorker

class MainActivity : FragmentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var isBiometricPromptShowing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val openUpdatesFromNotification = intent?.getBooleanExtra(
            UpdateCheckWorker.EXTRA_OPEN_UPDATES,
            false
        ) == true

        setContent {
            val prefs by viewModel.preferences.collectAsState()
            val allSites by viewModel.allSites.collectAsState()
            val filteredSites by viewModel.filteredSites.collectAsState()
            val selectedTab by viewModel.selectedTab.collectAsState()
            val adminCount by viewModel.adminCount.collectAsState()
            val websiteCount by viewModel.websiteCount.collectAsState()
            val categories by viewModel.categories.collectAsState()
            val searchQuery by viewModel.searchQuery.collectAsState()
            val selectedFilter by viewModel.selectedFilter.collectAsState()
            val updateState by viewModel.updateState.collectAsState()
            val downloadState by viewModel.downloadState.collectAsState()
            val statusMessage by viewModel.statusMessage.collectAsState()

            var isUnlocked by remember { mutableStateOf(false) }
            var prefsLoaded by remember { mutableStateOf(false) }
            var lockInitialized by remember { mutableStateOf(false) }
            var activeWebSite by remember { mutableStateOf<SiteEntity?>(null) }
            var showEditor by remember { mutableStateOf(false) }
            var editingSite by remember { mutableStateOf<SiteEntity?>(null) }
            val snackbarHostState = remember { SnackbarHostState() }
            val lifecycleOwner = LocalLifecycleOwner.current

            // Read persisted preferences directly from DataStore so we never flash unlocked on cold start
            LaunchedEffect(Unit) {
                val loadedPrefs = viewModel.getSavedPreferences()
                lockInitialized = true
                isUnlocked = !loadedPrefs.biometricLockEnabled
                prefsLoaded = true
                if (loadedPrefs.biometricLockEnabled) {
                    promptBiometric(onSuccess = { isUnlocked = true })
                }
            }

            // If user turns off biometric lock in Settings, ensure app stays unlocked
            LaunchedEffect(prefs.biometricLockEnabled) {
                if (lockInitialized && !prefs.biometricLockEnabled) {
                    isUnlocked = true
                }
            }

            // Re-lock whenever the user leaves the app (Home / Recent Apps / Screen Off)
            // and automatically prompt biometric when they return.
            DisposableEffect(lifecycleOwner, prefs.biometricLockEnabled) {
                val observer = LifecycleEventObserver { _, event ->
                    if (!prefs.biometricLockEnabled) return@LifecycleEventObserver
                    when (event) {
                        Lifecycle.Event.ON_STOP -> {
                            if (!isBiometricPromptShowing) {
                                isUnlocked = false
                            }
                        }
                        Lifecycle.Event.ON_RESUME -> {
                            if (prefsLoaded && !isUnlocked && !isBiometricPromptShowing) {
                                promptBiometric(onSuccess = { isUnlocked = true })
                            }
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            // Request notification permission on Android 13+
            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { /* no-op */ }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            LaunchedEffect(statusMessage) {
                statusMessage?.let {
                    snackbarHostState.showSnackbar(it)
                    viewModel.clearStatusMessage()
                }
            }

            val exportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/json")
            ) { uri -> uri?.let { viewModel.exportBackup(it) } }

            val importLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri -> uri?.let { viewModel.importBackup(it) } }

            AdminHubTheme(darkTheme = prefs.darkThemeEnabled) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    if (!prefsLoaded) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background
                        ) {}
                    } else if (!isUnlocked) {
                        LockScreen(onUnlockClick = { promptBiometric { isUnlocked = true } })
                    } else {
                        val navController = rememberNavController()

                        LaunchedEffect(openUpdatesFromNotification) {
                            if (openUpdatesFromNotification) {
                                navController.navigate("settings")
                            }
                        }

                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) }
                        ) { _ ->
                            NavHost(
                                navController = navController,
                                startDestination = "home"
                            ) {
                                composable("home") {
                                    HomeScreen(
                                        sites = filteredSites,
                                        selectedTab = selectedTab,
                                        adminCount = adminCount,
                                        websiteCount = websiteCount,
                                        categories = categories,
                                        searchQuery = searchQuery,
                                        selectedFilter = selectedFilter,
                                        isGridView = prefs.isGridView,
                                        hasUpdateAvailable = updateState is UpdateUiState.Available,
                                        onTabSelect = viewModel::onSelectTab,
                                        onSearchChange = viewModel::onSearchQueryChange,
                                        onFilterSelect = viewModel::onSelectFilter,
                                        onToggleViewMode = viewModel::toggleViewMode,
                                        onAddClick = {
                                            editingSite = null
                                            showEditor = true
                                        },
                                        onEditClick = { site ->
                                            editingSite = site
                                            showEditor = true
                                        },
                                        onOpenSite = { site, forceExternal ->
                                            viewModel.markOpened(site.id)
                                            val openExternal = forceExternal ||
                                                (site.openExternally ?: prefs.openExternallyByDefault)
                                            if (openExternal) {
                                                openUrlExternally(site.url)
                                            } else {
                                                activeWebSite = site
                                                navController.navigate("webview")
                                            }
                                        },
                                        onToggleFavorite = viewModel::toggleFavorite,
                                        onRefreshIcon = viewModel::refreshSiteMetadata,
                                        onRefreshAllIcons = viewModel::refreshAllMetadata,
                                        onDeleteSite = viewModel::deleteSite,
                                        onOpenSettings = { navController.navigate("settings") }
                                    )
                                }

                                composable("webview") {
                                    val site = activeWebSite?.let { current ->
                                        allSites.firstOrNull { it.id == current.id } ?: current
                                    }
                                    if (site != null) {
                                        AdminWebViewScreen(
                                            siteName = site.name,
                                            initialUrl = site.url,
                                            savedUsername = site.savedUsername,
                                            savedPassword = site.savedPassword,
                                            onSaveCredentials = { user, pass ->
                                                viewModel.saveCredentials(site.id, user, pass)
                                            },
                                            onClose = { navController.popBackStack() },
                                            onOpenExternal = { url -> openUrlExternally(url) }
                                        )
                                    } else {
                                        LaunchedEffect(Unit) { navController.popBackStack() }
                                    }
                                }

                                composable("settings") {
                                    SettingsScreen(
                                        preferences = prefs,
                                        updateState = updateState,
                                        downloadState = downloadState,
                                        onBack = { navController.popBackStack() },
                                        onSaveGithubRepo = viewModel::saveGithubRepo,
                                        onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
                                        onDownloadUpdate = viewModel::startUpdateDownload,
                                        onResetDownload = viewModel::resetDownloadState,
                                        onToggleAutoCheck = viewModel::setAutoCheckUpdates,
                                        onToggleDarkTheme = viewModel::setDarkTheme,
                                        onToggleOpenExternally = viewModel::setOpenExternally,
                                        onToggleBiometric = viewModel::setBiometricLock,
                                        onExportBackup = {
                                            exportLauncher.launch("adminhub-backup.json")
                                        },
                                        onImportBackup = {
                                            importLauncher.launch(arrayOf("application/json", "*/*"))
                                        }
                                    )
                                }
                            }
                        }

                        if (showEditor) {
                            SiteEditorSheet(
                                editingSite = editingSite,
                                defaultEntryType = selectedTab,
                                onDismiss = { showEditor = false },
                                onSave = { id, rawUrl, customName, category, autoAdmin, openExternally, savedUser, savedPass, customIconUri, removeCustomIcon, entryType ->
                                    viewModel.saveSite(
                                        id = id,
                                        rawUrl = rawUrl,
                                        customName = customName,
                                        category = category,
                                        autoAppendAdmin = autoAdmin,
                                        openExternally = openExternally,
                                        savedUsername = savedUser,
                                        savedPassword = savedPass,
                                        customIconUri = customIconUri,
                                        removeCustomIcon = removeCustomIcon,
                                        entryType = entryType
                                    )
                                    showEditor = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun openUrlExternally(url: String) {
        runCatching {
            val customTabsIntent = CustomTabsIntent.Builder().build()
            customTabsIntent.launchUrl(this, Uri.parse(url))
        }.onFailure {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    private fun promptBiometric(onSuccess: () -> Unit) {
        if (isBiometricPromptShowing) return
        val biometricManager = BiometricManager.from(this)

        val promptInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            if (biometricManager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
                onSuccess()
                return
            }
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("فتح AdminHub")
                .setSubtitle("تحقق من هويتك بالبصمة أو رمز الجهاز")
                .setAllowedAuthenticators(authenticators)
                .build()
        } else {
            val canStrong = biometricManager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            ) == BiometricManager.BIOMETRIC_SUCCESS
            if (!canStrong) {
                onSuccess()
                return
            }
            @Suppress("DEPRECATION")
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("فتح AdminHub")
                .setSubtitle("تحقق من هويتك بالبصمة أو رمز الجهاز")
                .setDeviceCredentialAllowed(true)
                .build()
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    isBiometricPromptShowing = false
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    isBiometricPromptShowing = false
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                }
            }
        )
        isBiometricPromptShowing = true
        runCatching {
            prompt.authenticate(promptInfo)
        }.onFailure {
            isBiometricPromptShowing = false
        }
    }
}

@Composable
private fun LockScreen(onUnlockClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "AdminHub مقفل",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "استخدم البصمة أو رمز الجهاز لفتح لوحات التحكم",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onUnlockClick) {
                Text("فتح القفل", fontWeight = FontWeight.Bold)
            }
        }
    }
}
