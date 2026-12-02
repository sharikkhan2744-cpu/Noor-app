package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.AuthScreen
import com.example.auth.attemptAutoSignIn
import com.example.core.configureAppCheck
import com.example.data.local.ProviderPreferencesStore
import com.example.data.remote.FirestoreRepository
import com.example.ui.components.StudioNavigationShell
import com.example.ui.navigation.StudioRoutes
import com.example.ui.screens.AccountSecurityScreen
import com.example.ui.screens.AiVideoStudioScreen
import com.example.ui.screens.AudioStudioScreen
import com.example.ui.screens.AvatarStudioScreen
import com.example.ui.screens.DocumentaryCreatorScreen
import com.example.ui.screens.DownloadsOfflineScreen
import com.example.ui.screens.FactCheckerScreen
import com.example.ui.screens.HadithLibraryScreen
import com.example.ui.screens.HelpScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImageStudioScreen
import com.example.ui.screens.ImageToVideoScreen
import com.example.ui.screens.IslamicAiAssistantScreen
import com.example.ui.screens.IslamicHistoryScreen
import com.example.ui.screens.IslamicResearchScreen
import com.example.ui.screens.MediaLibraryScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.ProvidersScreen
import com.example.ui.screens.QuranLibraryScreen
import com.example.ui.screens.ScriptStudioScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SubtitleStudioScreen
import com.example.ui.screens.TafsirScreen
import com.example.ui.screens.UnifiedSearchScreen
import com.example.ui.screens.VideoEditorScreen
import com.example.ui.screens.VoiceStudioScreen
import com.example.ui.theme.NoorStudioTheme
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.IslamicLibraryViewModel
import com.example.ui.viewmodel.StudioViewModel
import kotlinx.coroutines.launch
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class MainActivity : ComponentActivity() {

    private val sharedAuthVm: AuthViewModel by viewModels {
        AuthViewModel.provideFactory(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // App Check MUST be configured before Firebase AI / Firestore / edge-to-edge UI
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        intent?.data?.toString()?.let { link ->
            sharedAuthVm.handleIncomingEmailLink(link)
        }
        setContent {
            val prefsStore = remember { ProviderPreferencesStore(applicationContext) }
            val isDarkMode by prefsStore.observeDarkMode().collectAsStateWithLifecycle(initialValue = true)
            val themeScope = rememberCoroutineScope()
            NoorStudioTheme(darkTheme = isDarkMode) {
                NoorStudioRoot(
                    isDarkMode = isDarkMode,
                    onSetDarkMode = { enabled ->
                        themeScope.launch { prefsStore.setDarkMode(enabled) }
                    },
                    authVm = sharedAuthVm
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.toString()?.let { link ->
            sharedAuthVm.handleIncomingEmailLink(link)
        }
    }
}

private fun authStateFlow(auth: FirebaseAuth): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    auth.addAuthStateListener(listener)
    awaitClose { auth.removeAuthStateListener(listener) }
}

@Composable
fun NoorStudioRoot(
    isDarkMode: Boolean = true,
    onSetDarkMode: (Boolean) -> Unit = {},
    authVm: AuthViewModel = viewModel(
        factory = AuthViewModel.provideFactory(LocalContext.current.applicationContext)
    )
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val firebaseReady = remember(context) {
        if (FirebaseApp.getApps(context).isEmpty()) {
            runCatching { FirebaseApp.initializeApp(context) != null }.getOrDefault(false)
        } else {
            true
        }
    }
    if (!firebaseReady) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Firebase Configuration Missing",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "This APK was built without app/google-services.json. Commit app/google-services.json or set GOOGLE_SERVICES_JSON_BASE64 in GitHub Secrets and rebuild.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        return
    }

    val authFlow = remember { authStateFlow(Firebase.auth) }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    LaunchedEffect(user?.uid) {
        if (user == null) {
            authVm.resetOnSignOut()
        }
    }
    if (user == null) {
        AuthScreen(onAuthSuccess = {}, authVm = authVm)
    } else {
        key(user.uid) {
            val appCtx = context.applicationContext
            LaunchedEffect(user.uid) {
                authVm.refreshSecuritySnapshot()
                val safeDisplayName = user.displayName?.takeIf { it.isNotBlank() }
                    ?: user.phoneNumber?.takeIf { it.isNotBlank() }
                    ?: user.email?.substringBefore('@')?.takeIf { it.isNotBlank() }
                    ?: "Creator"
                FirestoreRepository(appCtx).ensureUserProfile(
                    userId = user.uid,
                    displayName = safeDisplayName,
                    photoUrl = user.photoUrl?.toString()
                )
            }

            val studioVm: StudioViewModel = viewModel(
                key = "studio_${user.uid}",
                factory = StudioViewModel.provideFactory(appCtx, user.uid)
            )
            val islamicVm: IslamicLibraryViewModel = viewModel(
                key = "islamic_${user.uid}",
                factory = IslamicLibraryViewModel.provideFactory(appCtx, user.uid)
            )

            StudioAppHost(
                studioVm = studioVm,
                islamicVm = islamicVm,
                authVm = authVm,
                isDarkMode = isDarkMode,
                onSetDarkMode = onSetDarkMode
            )
        }
    }
}

@Composable
private fun StudioAppHost(
    studioVm: StudioViewModel,
    islamicVm: IslamicLibraryViewModel,
    authVm: AuthViewModel,
    isDarkMode: Boolean,
    onSetDarkMode: (Boolean) -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: StudioRoutes.HOME
    val snackbarHostState = remember { SnackbarHostState() }

    val studioBanner by studioVm.statusBanner.collectAsStateWithLifecycle()
    val islamicBanner by islamicVm.bannerMessage.collectAsStateWithLifecycle()

    LaunchedEffect(studioBanner) {
        studioBanner?.let {
            snackbarHostState.showSnackbar(it)
            studioVm.clearBanner()
        }
    }
    LaunchedEffect(islamicBanner) {
        islamicBanner?.let {
            snackbarHostState.showSnackbar(it)
            islamicVm.clearBanner()
        }
    }

    fun navigateTo(route: String) {
        if (route == currentRoute) return
        navController.navigate(route) {
            launchSingleTop = true
            popUpTo(StudioRoutes.HOME) { saveState = true }
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpandedScreen = maxWidth >= 840.dp
        StudioNavigationShell(
            currentRoute = currentRoute,
            onNavigate = ::navigateTo,
            snackbarHostState = snackbarHostState,
            isExpandedScreen = isExpandedScreen,
            isDarkMode = isDarkMode,
            onToggleTheme = { onSetDarkMode(!isDarkMode) }
        ) { _ ->
            NavHost(
                navController = navController,
                startDestination = StudioRoutes.HOME,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(StudioRoutes.HOME) {
                    HomeScreen(studioVm = studioVm, onNavigate = ::navigateTo)
                }
                composable(StudioRoutes.AI_ASSISTANT) {
                    IslamicAiAssistantScreen(studioVm = studioVm, onNavigate = ::navigateTo)
                }
                composable(StudioRoutes.AI_VIDEO) {
                    AiVideoStudioScreen(
                        studioVm = studioVm,
                        onOpenVideoEditor = { navigateTo(StudioRoutes.VIDEO_EDITOR) }
                    )
                }
                composable(StudioRoutes.DOCUMENTARY) {
                    DocumentaryCreatorScreen(studioVm = studioVm, onNavigate = ::navigateTo)
                }
                composable(StudioRoutes.SCRIPT_STUDIO) {
                    ScriptStudioScreen(studioVm = studioVm, islamicVm = islamicVm, onNavigate = ::navigateTo)
                }
                composable(StudioRoutes.IMAGE_STUDIO) {
                    ImageStudioScreen(studioVm = studioVm)
                }
                composable(StudioRoutes.IMAGE_TO_VIDEO) {
                    ImageToVideoScreen(studioVm = studioVm)
                }
                composable(StudioRoutes.AVATAR_STUDIO) {
                    AvatarStudioScreen(studioVm = studioVm, onNavigate = ::navigateTo)
                }
                composable(StudioRoutes.VOICE_STUDIO) {
                    VoiceStudioScreen(studioVm = studioVm)
                }
                composable(StudioRoutes.AUDIO_STUDIO) {
                    AudioStudioScreen(studioVm = studioVm)
                }
                composable(StudioRoutes.VIDEO_EDITOR) {
                    VideoEditorScreen(
                        studioVm = studioVm,
                        onNavigateToVideoStudio = { navigateTo(StudioRoutes.AI_VIDEO) }
                    )
                }
                composable(StudioRoutes.SUBTITLES) {
                    SubtitleStudioScreen(studioVm = studioVm)
                }
                composable(StudioRoutes.QURAN) {
                    QuranLibraryScreen(islamicVm = islamicVm)
                }
                composable(StudioRoutes.TAFSIR) {
                    TafsirScreen(islamicVm = islamicVm)
                }
                composable(StudioRoutes.HADITH) {
                    HadithLibraryScreen(islamicVm = islamicVm)
                }
                composable(StudioRoutes.HISTORY) {
                    IslamicHistoryScreen(
                        islamicVm = islamicVm,
                        studioVm = studioVm,
                        onNavigate = ::navigateTo
                    )
                }
                composable(StudioRoutes.ISLAMIC_RESEARCH) {
                    IslamicResearchScreen(islamicVm = islamicVm)
                }
                composable(StudioRoutes.FACT_CHECKER) {
                    FactCheckerScreen(islamicVm = islamicVm, studioVm = studioVm)
                }
                composable(StudioRoutes.SEARCH) {
                    UnifiedSearchScreen(
                        islamicVm = islamicVm,
                        studioVm = studioVm,
                        onNavigate = ::navigateTo
                    )
                }
                composable(StudioRoutes.PROJECTS) {
                    ProjectsScreen(
                        studioVm = studioVm,
                        islamicVm = islamicVm,
                        onOpenProjectInVideoStudio = { navigateTo(StudioRoutes.AI_VIDEO) },
                        onOpenProjectInEditor = { navigateTo(StudioRoutes.VIDEO_EDITOR) }
                    )
                }
                composable(StudioRoutes.MEDIA_LIBRARY) {
                    MediaLibraryScreen(studioVm = studioVm)
                }
                composable(StudioRoutes.DOWNLOADS) {
                    DownloadsOfflineScreen(islamicVm = islamicVm, studioVm = studioVm)
                }
                composable(StudioRoutes.PROVIDERS) {
                    ProvidersScreen(studioVm = studioVm, islamicVm = islamicVm)
                }
                composable(StudioRoutes.ACCOUNT_SECURITY) {
                    AccountSecurityScreen(authVm = authVm)
                }
                composable(StudioRoutes.SETTINGS) {
                    SettingsScreen(
                        studioVm = studioVm,
                        isDarkMode = isDarkMode,
                        onToggleDarkMode = onSetDarkMode,
                        onOpenAccountSecurity = { navigateTo(StudioRoutes.ACCOUNT_SECURITY) }
                    )
                }
                composable(StudioRoutes.HELP) {
                    HelpScreen()
                }
            }
        }
    }
}
