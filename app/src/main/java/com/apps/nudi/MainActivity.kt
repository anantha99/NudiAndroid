package com.apps.nudi

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apps.nudi.accessibility.NudiAccessibilityService
import com.apps.nudi.dictation.DictationState
import com.apps.nudi.overlay.FloatingBubbleState
import com.apps.nudi.overlay.FloatingBubbleService
import com.apps.nudi.results.ResultRecord
import com.apps.nudi.setup.OnboardingStep
import com.apps.nudi.setup.SetupUiState
import com.apps.nudi.setup.SetupViewModel
import com.apps.nudi.transcription.SpeechLanguage
import com.apps.nudi.ui.theme.NudiTheme
import kotlin.math.roundToInt

private val NudiBackground = Color(0xFF141311)
private val NudiSurface = Color(0xFF191816)
private val NudiSurfaceRaised = Color(0xFF1F1E1B)
private val NudiBorder = Color(0xFF2A2825)
private val NudiBorderStrong = Color(0xFF3A3631)
private val NudiText = Color(0xFFE8E4DF)
private val NudiTextStrong = Color(0xFFF2F0EC)
private val NudiMuted = Color(0xFF8C8882)
private val NudiSubtle = Color(0xFF4A4742)
private val NudiAccent = Color(0xFFC59B6D)
private val NudiAccentSoft = Color(0xFFDBC3A8)
private val NudiDanger = Color(0xFFDC6B5A)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NudiTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = NudiBackground,
                ) { innerPadding ->
                    NudiSetupScreen(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
private fun NudiSetupScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coordinator = remember { AppGraph.dictationCoordinator(context) }
    val setupViewModel: SetupViewModel = viewModel(factory = SetupViewModel.factory(context))
    val historyStore = remember { AppGraph.resultHistoryStore(context) }
    val setupState by setupViewModel.uiState.collectAsState()
    val dictationState by coordinator.state.collectAsState()
    val bubbleRunning by FloatingBubbleState.running.collectAsState()
    val recentResults by historyStore.records.collectAsState()

    var refreshTick by remember { mutableIntStateOf(0) }
    var apiKey by remember { mutableStateOf("") }
    var sarvamKey by remember { mutableStateOf("") }
    var geminiKey by remember { mutableStateOf("") }
    var notificationRequestAttempted by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick += 1
                setupViewModel.refresh()
                historyStore.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micGranted = remember(refreshTick) { hasPermission(context, Manifest.permission.RECORD_AUDIO) }
    val notificationsGranted = remember(refreshTick) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
    }
    val overlayGranted = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val accessibilityEnabled = remember(refreshTick) { isAccessibilityEnabled(context) }

    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshTick += 1
        setupViewModel.refresh()
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationRequestAttempted = true
        refreshTick += 1
        setupViewModel.refresh()
    }

    LaunchedEffect(
        setupState.onboardingCompleted,
        micGranted,
        overlayGranted,
        accessibilityEnabled,
        notificationsGranted,
        setupState.hasApiKey,
    ) {
        setupViewModel.syncCompletedOnboardingStep(
            microphoneGranted = micGranted,
            overlayGranted = overlayGranted,
            accessibilityEnabled = accessibilityEnabled,
            notificationsGranted = notificationsGranted,
        )
    }

    fun continueAfterRequirement() {
        if (setupState.onboardingCompleted) {
            setupViewModel.nextRequiredStep(
                microphoneGranted = micGranted,
                overlayGranted = overlayGranted,
                accessibilityEnabled = accessibilityEnabled,
                notificationsGranted = notificationsGranted,
            )
        } else {
            setupViewModel.advanceOnboarding()
        }
    }

    val allRequiredReady = micGranted && overlayGranted && accessibilityEnabled &&
        (setupState.hasApiKey || setupState.hasSarvamKey)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NudiBackground),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(280.dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(NudiAccent.copy(alpha = 0.16f), Color.Transparent),
                    ),
                    shape = CircleShape,
                ),
        )

        when (setupState.currentStep) {
            OnboardingStep.Welcome -> WelcomeScreen(onPrimary = setupViewModel::advanceOnboarding)
            OnboardingStep.PrivacyPolicy -> PrivacyPolicyScreen(
                onPrimary = setupViewModel::advanceOnboarding,
                onOpenPolicy = { openPrivacyPolicy(context) },
            )
            OnboardingStep.Microphone -> MicrophoneScreen(
                granted = micGranted,
                onPrimary = {
                    if (micGranted) continueAfterRequirement() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
            )
            OnboardingStep.Overlay -> OverlayScreen(
                granted = overlayGranted,
                onPrimary = {
                    if (overlayGranted) continueAfterRequirement() else openOverlaySettings(context)
                },
            )
            OnboardingStep.AccessibilityService -> AccessibilityScreen(
                granted = accessibilityEnabled,
                onPrimary = {
                    if (accessibilityEnabled) continueAfterRequirement() else context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
            )
            OnboardingStep.Notifications -> NotificationsScreen(
                granted = notificationsGranted,
                needsRuntimePermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                requestAttempted = notificationRequestAttempted,
                onPrimary = {
                    if (notificationsGranted || notificationRequestAttempted || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        continueAfterRequirement()
                    } else {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
            )
            OnboardingStep.GroqKey -> GroqKeyScreen(
                setupState = setupState,
                apiKey = apiKey,
                onApiKeyChange = { apiKey = it },
                onSave = {
                    if (apiKey.isNotBlank()) {
                        setupViewModel.saveApiKey(apiKey)
                        apiKey = ""
                    } else {
                        setupViewModel.ensureEngineSelected()
                    }
                    continueAfterRequirement()
                },
                onTest = { setupViewModel.validateApiKey(apiKey) },
                onOpenGroq = { openGroqConsole(context) },
            )
            OnboardingStep.SarvamKey -> SarvamKeyScreen(
                setupState = setupState,
                apiKey = sarvamKey,
                onApiKeyChange = { sarvamKey = it },
                onSave = {
                    if (sarvamKey.isNotBlank()) {
                        setupViewModel.saveSarvamKey(sarvamKey)
                        sarvamKey = ""
                    }
                    setupViewModel.advanceOnboarding()
                },
                onOpenSarvam = { openSarvamDashboard(context) },
            )
            OnboardingStep.GeminiKey -> GeminiKeyScreen(
                setupState = setupState,
                apiKey = geminiKey,
                onApiKeyChange = { geminiKey = it },
                onSave = {
                    if (geminiKey.isNotBlank()) {
                        setupViewModel.saveGeminiKey(geminiKey)
                        geminiKey = ""
                    }
                    setupViewModel.advanceOnboarding()
                },
                onOpenGemini = { openGeminiConsole(context) },
            )
            OnboardingStep.AllSet -> ReadyScreen(
                setupState = setupState,
                dictationState = dictationState,
                micGranted = micGranted,
                overlayGranted = overlayGranted,
                accessibilityEnabled = accessibilityEnabled,
                notificationsGranted = notificationsGranted,
                allRequiredReady = allRequiredReady,
                bubbleRunning = bubbleRunning,
                recentResults = recentResults,
                onOpenResult = { record -> openResult(context, record) },
                onShareResult = { record -> shareResult(context, record) },
                onSelectLanguage = setupViewModel::selectSpeechLanguage,
                onStart = {
                    if (allRequiredReady) {
                        setupViewModel.ensureEngineSelected()
                        setupViewModel.completeOnboarding()
                        startBubbleService(context)
                        FloatingBubbleState.markRunning(true)
                    } else {
                        setupViewModel.nextRequiredStep(
                            microphoneGranted = micGranted,
                            overlayGranted = overlayGranted,
                            accessibilityEnabled = accessibilityEnabled,
                            notificationsGranted = notificationsGranted,
                        )
                    }
                },
                onStop = {
                    context.stopService(Intent(context, FloatingBubbleService::class.java))
                    FloatingBubbleState.markRunning(false)
                },
            )
        }
    }
}

@Composable
private fun WelcomeScreen(onPrimary: () -> Unit) {
    OnboardingFrame(
        step = OnboardingStep.Welcome,
        title = "Nudi.",
        subtitle = "To speak.",
        body = "A quiet instrument for thought. Speak, and watch your words appear anywhere.",
        primaryLabel = "Get started",
        onPrimary = onPrimary,
        centerContent = true,
    ) {
        Spacer(Modifier.height(48.dp))
        NudiLogoOrb(size = 76)
    }
}

@Composable
private fun PrivacyPolicyScreen(onPrimary: () -> Unit, onOpenPolicy: () -> Unit) {
    OnboardingFrame(
        step = OnboardingStep.PrivacyPolicy,
        title = "Before we begin.",
        body = "A brief word on what Nudi collects, and what it does not.",
        primaryLabel = "I agree & continue",
        onPrimary = onPrimary,
    ) {
        DarkCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                PolicySection(
                    title = "What we collect",
                    body = "Nudi sends recordings you choose to make to Groq's transcription API. Groq processes the audio and returns text. Your Groq API key is stored on this device.",
                )
                PolicySection(
                    title = "What we do not collect",
                    body = "Nudi does not require an account, ads, or a Nudi server. It does not upload your screen content to Groq.",
                )
                PolicySection(
                    title = "Text insertion",
                    body = "Accessibility is used to find the active text field and insert the transcript after you ask Nudi to dictate. If insertion fails, Nudi may briefly place the transcript on your clipboard so you can paste it manually.",
                )
                PolicySection(
                    title = "Your control",
                    body = "You can stop the bubble, revoke permissions, or clear Nudi app data in Android Settings to remove saved data.",
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedNudiButton(
            label = "Read full privacy policy",
            onClick = onOpenPolicy,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MicrophoneScreen(granted: Boolean, onPrimary: () -> Unit) {
    OnboardingFrame(
        step = OnboardingStep.Microphone,
        title = "The power of hearing.",
        body = "Nudi uses Groq's cloud transcription for fast, precise understanding. We need your microphone to capture the words you choose to dictate.",
        primaryLabel = if (granted) "Continue" else "Allow microphone",
        onPrimary = onPrimary,
        status = if (granted) "Microphone allowed" else "Permission needed",
    ) {
        PermissionDialogMock()
    }
}

@Composable
private fun OverlayScreen(granted: Boolean, onPrimary: () -> Unit) {
    OnboardingFrame(
        step = OnboardingStep.Overlay,
        title = "Always present.",
        body = "Nudi lives as a quiet bubble above your other apps, ready when you are. Enable display over apps to allow this.",
        primaryLabel = if (granted) "Continue" else "Enable overlay",
        onPrimary = onPrimary,
        status = if (granted) "Floating bubble allowed" else "Permission needed",
    ) {
        OverlayVisual()
    }
}

@Composable
private fun AccessibilityScreen(granted: Boolean, onPrimary: () -> Unit) {
    OnboardingFrame(
        step = OnboardingStep.AccessibilityService,
        title = "Knows where to land.",
        body = "Nudi uses Android Accessibility to find the active text field, so transcribed text lands exactly where you want it.",
        primaryLabel = if (granted) "Continue" else "Enable accessibility service",
        onPrimary = onPrimary,
        status = if (granted) "Text insertion enabled" else "Permission needed",
    ) {
        AccessibilityVisual()
        FinePrint("Nudi uses Accessibility to locate editable fields and insert dictated text at your request. If direct insertion fails, it may briefly use the clipboard for manual paste.")
    }
}

@Composable
private fun NotificationsScreen(
    granted: Boolean,
    needsRuntimePermission: Boolean,
    requestAttempted: Boolean,
    onPrimary: () -> Unit,
) {
    OnboardingFrame(
        step = OnboardingStep.Notifications,
        title = "Stay in the know.",
        body = "Android shows a notification while Nudi's floating dictation bubble is running. It is for service status and control, not marketing.",
        primaryLabel = when {
            granted -> "Continue"
            requestAttempted -> "Continue"
            needsRuntimePermission -> "Allow notifications"
            else -> "Continue"
        },
        onPrimary = onPrimary,
        status = when {
            granted -> "Notifications ready"
            requestAttempted -> "Notifications not allowed"
            else -> "Permission needed"
        },
    ) {
        NotificationVisual()
        FinePrint("Required on Android 13 and above for the visible service notification. You can continue without it and change it later in Android Settings.")
    }
}

@Composable
private fun GroqKeyScreen(
    setupState: SetupUiState,
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    onSave: () -> Unit,
    onTest: () -> Unit,
    onOpenGroq: () -> Unit,
) {
    OnboardingFrame(
        step = OnboardingStep.GroqKey,
        title = "The engine.",
        body = "Nudi uses Groq's lightning-fast inference. Enter your API key below to connect transcription, or skip if you'll use Sarvam on the next step.",
        primaryLabel = if (apiKey.isNotBlank() || setupState.hasApiKey) "Save & continue" else "Skip for now",
        primaryEnabled = true,
        onPrimary = onSave,
        status = setupState.apiKeyStatusMessage,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = "Groq API Key",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = NudiMuted,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                ),
            )
            OutlinedTextField(
                value = apiKey,
                onValueChange = onApiKeyChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("gsk_...", color = NudiSubtle) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password,
                ),
                textStyle = TextStyle(
                    color = NudiText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    letterSpacing = 1.sp,
                ),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NudiAccent,
                    unfocusedBorderColor = NudiBorderStrong,
                    cursorColor = NudiAccent,
                    focusedContainerColor = NudiSurfaceRaised,
                    unfocusedContainerColor = NudiSurfaceRaised,
                ),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedNudiButton(
                    label = if (setupState.isTestingKey) "Testing..." else "Test key",
                    enabled = !setupState.isTestingKey && (apiKey.isNotBlank() || setupState.hasApiKey),
                    onClick = onTest,
                    modifier = Modifier.weight(1f),
                )
                OutlinedNudiButton(
                    label = "Get key",
                    onClick = onOpenGroq,
                    modifier = Modifier.weight(1f),
                )
            }
            FinePrint("Your key is stored encrypted on this device and used only to call Groq.")
        }
    }
}

@Composable
private fun ProviderKeyField(
    label: String,
    placeholder: String,
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(
            color = NudiMuted,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
        ),
    )
    OutlinedTextField(
        value = apiKey,
        onValueChange = onApiKeyChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = NudiSubtle) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
        ),
        textStyle = TextStyle(
            color = NudiText,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            letterSpacing = 1.sp,
        ),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = NudiAccent,
            unfocusedBorderColor = NudiBorderStrong,
            cursorColor = NudiAccent,
            focusedContainerColor = NudiSurfaceRaised,
            unfocusedContainerColor = NudiSurfaceRaised,
        ),
    )
}

@Composable
private fun SarvamKeyScreen(
    setupState: SetupUiState,
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    onSave: () -> Unit,
    onOpenSarvam: () -> Unit,
) {
    OnboardingFrame(
        step = OnboardingStep.SarvamKey,
        title = "Speak your language.",
        body = "Sarvam's saaras model transcribes 22 Indian languages and code-mixed speech. Add a key to dictate in Kannada, Hindi, Tamil and more — or skip to use Groq only.",
        primaryLabel = if (apiKey.isNotBlank() || setupState.hasSarvamKey) "Save & continue" else "Skip for now",
        primaryEnabled = true,
        onPrimary = onSave,
        status = setupState.sarvamKeyStatusMessage,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ProviderKeyField(
                label = "Sarvam API Key",
                placeholder = "Paste your key",
                apiKey = apiKey,
                onApiKeyChange = onApiKeyChange,
            )
            OutlinedNudiButton(
                label = "Get key at dashboard.sarvam.ai",
                onClick = onOpenSarvam,
                modifier = Modifier.fillMaxWidth(),
            )
            FinePrint("Your key is stored encrypted on this device and used only to call Sarvam.")
        }
    }
}

@Composable
private fun GeminiKeyScreen(
    setupState: SetupUiState,
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    onSave: () -> Unit,
    onOpenGemini: () -> Unit,
) {
    OnboardingFrame(
        step = OnboardingStep.GeminiKey,
        title = "The brain.",
        body = "A Google Gemini key powers upcoming Ask Nudi tasks: long-press the bubble, say what you want done. Optional today — dictation works without it.",
        primaryLabel = if (apiKey.isNotBlank() || setupState.hasGeminiKey) "Save & continue" else "Skip for now",
        primaryEnabled = true,
        onPrimary = onSave,
        status = setupState.geminiKeyStatusMessage,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ProviderKeyField(
                label = "Gemini API Key",
                placeholder = "AIza...",
                apiKey = apiKey,
                onApiKeyChange = onApiKeyChange,
            )
            OutlinedNudiButton(
                label = "Get key at aistudio.google.com",
                onClick = onOpenGemini,
                modifier = Modifier.fillMaxWidth(),
            )
            FinePrint("Your key is stored encrypted on this device and used only to call Gemini.")
        }
    }
}

@Composable
private fun ReadyScreen(
    setupState: SetupUiState,
    dictationState: DictationState,
    micGranted: Boolean,
    overlayGranted: Boolean,
    accessibilityEnabled: Boolean,
    notificationsGranted: Boolean,
    allRequiredReady: Boolean,
    bubbleRunning: Boolean,
    recentResults: List<ResultRecord>,
    onOpenResult: (ResultRecord) -> Unit,
    onShareResult: (ResultRecord) -> Unit,
    onSelectLanguage: (SpeechLanguage) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    OnboardingFrame(
        step = OnboardingStep.AllSet,
        title = if (setupState.onboardingCompleted) "Nudi is ready." else "You're ready.",
        body = "Open any app, tap a text field, then tap the Nudi bubble to speak. Tap again to stop and insert.",
        primaryLabel = if (allRequiredReady) null else "Continue setup",
        primaryEnabled = true,
        onPrimary = onStart,
        showProgress = !setupState.onboardingCompleted,
    ) {
        NudiLogoOrb(size = 92)
        Spacer(Modifier.height(22.dp))
        DarkCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ChecklistRow("Speech key connected", setupState.hasApiKey || setupState.hasSarvamKey)
                ChecklistRow("Microphone allowed", micGranted)
                ChecklistRow("Floating bubble allowed", overlayGranted)
                ChecklistRow("Text insertion enabled", accessibilityEnabled)
                ChecklistRow("Notifications allowed", notificationsGranted)
            }
        }
        Spacer(Modifier.height(12.dp))
        DarkCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Speech language", style = MaterialTheme.typography.labelLarge.copy(color = NudiAccent))
                var languageMenuOpen by remember { mutableStateOf(false) }
                Box {
                    OutlinedNudiButton(
                        label = setupState.speechLanguage.displayName,
                        onClick = { languageMenuOpen = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DropdownMenu(
                        expanded = languageMenuOpen,
                        onDismissRequest = { languageMenuOpen = false },
                    ) {
                        SpeechLanguage.entries.forEach { language ->
                            DropdownMenuItem(
                                text = { Text(language.displayName) },
                                onClick = {
                                    languageMenuOpen = false
                                    onSelectLanguage(language)
                                },
                            )
                        }
                    }
                }
                if (!setupState.hasSarvamKey) {
                    Text(
                        "Add a Sarvam key in setup for the best Indic language accuracy.",
                        style = MaterialTheme.typography.bodySmall.copy(color = NudiMuted),
                    )
                }
            }
        }
        if (recentResults.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            DarkCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Recent results", style = MaterialTheme.typography.labelLarge.copy(color = NudiAccent))
                    recentResults.take(5).forEach { record ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                record.title,
                                style = MaterialTheme.typography.bodyMedium.copy(color = NudiText),
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                            )
                            OutlinedNudiButton(label = "Open", onClick = { onOpenResult(record) })
                            OutlinedNudiButton(label = "Share", onClick = { onShareResult(record) })
                        }
                    }
                }
            }
        }
        if (allRequiredReady) {
            Spacer(Modifier.height(12.dp))
            DarkCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Bubble status", style = MaterialTheme.typography.labelLarge.copy(color = NudiAccent))
                    Text(
                        if (bubbleRunning) "Bubble is running" else dictationState.message,
                        style = MaterialTheme.typography.bodyMedium.copy(color = NudiText),
                    )
                    Text("Latest transcripts are not shown here for privacy.", style = MaterialTheme.typography.bodySmall.copy(color = NudiMuted))
                    BubblePowerSlider(
                        running = bubbleRunning,
                        onStart = onStart,
                        onStop = onStop,
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingFrame(
    step: OnboardingStep,
    title: String,
    body: String,
    primaryLabel: String?,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    status: String? = null,
    primaryEnabled: Boolean = true,
    showProgress: Boolean = true,
    centerContent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 32.dp, vertical = 20.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = if (centerContent) Arrangement.Center else Arrangement.Top,
        ) {
            if (centerContent) {
                content()
                Spacer(Modifier.height(34.dp))
            }

            Text(
                text = title,
                style = MaterialTheme.typography.displayMedium.copy(
                    color = NudiTextStrong,
                    fontFamily = FontFamily.Serif,
                    fontSize = if (title.length <= 8) 54.sp else 40.sp,
                    lineHeight = if (title.length <= 8) 58.sp else 44.sp,
                    fontWeight = FontWeight.Normal,
                ),
            )
            if (subtitle != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = NudiMuted,
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Light,
                    ),
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = NudiMuted,
                    lineHeight = 22.sp,
                ),
            )
            if (status != null) {
                Spacer(Modifier.height(16.dp))
                StatusPill(status)
            }
            Spacer(Modifier.height(28.dp))

            if (!centerContent) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    content = content,
                )
            }
        }

        if (primaryLabel != null) {
            NudiPrimaryButton(
                label = primaryLabel,
                enabled = primaryEnabled,
                onClick = onPrimary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (showProgress) {
            Spacer(Modifier.height(20.dp))
            ProgressDots(activeIndex = step.ordinal, total = OnboardingStep.entries.size)
        }
    }
}

@Composable
private fun NudiLogoMark(width: Int, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.nudi_logo_wave),
        contentDescription = null,
        modifier = modifier
            .width(width.dp)
            .height((width * 0.46f).dp),
    )
}

@Composable
private fun NudiLogoOrb(size: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(NudiSurfaceRaised)
            .border(1.dp, NudiBorderStrong, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size((size * 0.74f).dp)
                .clip(CircleShape)
                .background(NudiBackground)
                .border(1.dp, NudiBorder.copy(alpha = 0.72f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            NudiLogoMark(width = (size * 0.48f).roundToInt().coerceAtLeast(20))
        }
    }
}

@Composable
private fun BrandOrb(label: String, size: Int) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(NudiSurfaceRaised)
            .border(1.dp, NudiBorderStrong, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size((size * 0.72f).dp)
                .clip(CircleShape)
                .background(NudiAccent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = NudiBackground,
                fontSize = (size * 0.28f).sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Serif,
            )
        }
    }
}

@Composable
private fun DarkCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(NudiSurface)
            .border(1.dp, NudiBorder, RoundedCornerShape(24.dp)),
        content = content,
    )
}

@Composable
private fun PolicySection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                color = NudiAccent,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.4.sp,
            ),
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall.copy(
                color = NudiMuted,
                lineHeight = 19.sp,
            ),
        )
    }
}

@Composable
private fun PermissionDialogMock() {
    DarkCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            BrandOrb(label = "MIC", size = 52)
            Text(
                text = "Allow Nudi to record audio?",
                style = MaterialTheme.typography.titleMedium.copy(color = NudiTextStrong, fontWeight = FontWeight.Medium),
                textAlign = TextAlign.Center,
            )
            MockChoice("While using the app", selected = true)
            MockChoice("Only this time")
            MockChoice("Do not allow", muted = true)
        }
    }
}

@Composable
private fun MockChoice(label: String, selected: Boolean = false, muted: Boolean = false) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) NudiAccent else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = when {
                selected -> NudiBackground
                muted -> NudiMuted
                else -> NudiText
            },
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun OverlayVisual() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(330.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(242.dp)
                .height(316.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF1C1A18))
                .border(1.dp, NudiBorder, RoundedCornerShape(24.dp))
                .padding(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(8.dp)).background(NudiBorder))
                Box(Modifier.fillMaxWidth(0.72f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(NudiBorder))
                Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(4.dp)).background(NudiBorder))
                Box(Modifier.fillMaxWidth(0.86f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(NudiBorder))
                Spacer(Modifier.weight(1f))
                Box(Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(14.dp)).background(NudiBackground))
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 22.dp)
                .size(64.dp)
                .clip(CircleShape)
                .background(NudiBackground)
                .border(1.dp, NudiBorderStrong, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            NudiLogoOrb(size = 46)
        }
    }
}

@Composable
private fun AccessibilityVisual() {
    DarkCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.dp, Color.Transparent)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)).background(NudiBorder))
                Text("ACCESSIBILITY", color = NudiSubtle, fontSize = 11.sp, letterSpacing = 1.sp)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NudiSurfaceRaised)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NudiLogoOrb(size = 38)
                    Column {
                        Text("Nudi", color = NudiTextStrong, fontWeight = FontWeight.Medium)
                        Text("Dictation service", color = NudiSubtle, fontSize = 11.sp)
                    }
                }
                ToggleMock()
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(Modifier.width(116.dp).height(12.dp).clip(RoundedCornerShape(5.dp)).background(NudiBorder.copy(alpha = 0.45f)))
                Box(Modifier.width(46.dp).height(24.dp).clip(CircleShape).background(NudiBorder.copy(alpha = 0.45f)))
            }
        }
    }
}

@Composable
private fun ToggleMock() {
    Box(
        modifier = Modifier
            .width(48.dp)
            .height(26.dp)
            .clip(CircleShape)
            .background(NudiAccent)
            .padding(4.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(Modifier.size(18.dp).clip(CircleShape).background(NudiBackground))
    }
}

@Composable
private fun NotificationVisual() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ShadeLabel()
        NotificationCard(primary = true)
        NotificationCard(primary = false, alpha = 0.26f)
        NotificationCard(primary = false, alpha = 0.14f)
    }
}

@Composable
private fun ShadeLabel() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f).height(1.dp).background(NudiBorder))
        Text("NOTIFICATION SHADE", color = NudiSubtle, fontSize = 10.sp, letterSpacing = 1.sp)
        Box(Modifier.weight(1f).height(1.dp).background(NudiBorder))
    }
}

@Composable
private fun NotificationCard(primary: Boolean, alpha: Float = 1f) {
    DarkCard(modifier = Modifier.fillMaxWidth().background(Color.Transparent)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (primary) NudiSurfaceRaised else NudiBorder.copy(alpha = alpha))
                    .border(1.dp, if (primary) NudiBorderStrong else NudiBorder.copy(alpha = alpha), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (primary) {
                    NudiLogoMark(width = 18)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (primary) "Nudi" else "",
                    color = NudiTextStrong.copy(alpha = alpha),
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                )
                if (primary) {
                    Text(
                        text = "Dictation service is active. Tap the bubble to speak.",
                        color = NudiMuted.copy(alpha = alpha),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                } else {
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(NudiBorder.copy(alpha = alpha)))
                    Box(Modifier.fillMaxWidth(0.72f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(NudiBorder.copy(alpha = alpha)))
                }
            }
        }
    }
}

@Composable
private fun FinePrint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            color = NudiSubtle,
            lineHeight = 17.sp,
        ),
    )
}

@Composable
private fun StatusPill(label: String) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(NudiSurfaceRaised)
            .border(1.dp, NudiBorder, CircleShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(label, color = NudiAccentSoft, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ChecklistRow(label: String, checked: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (checked) NudiAccent else NudiBorderStrong),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (checked) "OK" else "", color = NudiBackground, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            text = label,
            color = if (checked) NudiText else NudiMuted,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BubblePowerSlider(
    running: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val density = LocalDensity.current
    val thumbSize = 54.dp
    val horizontalPadding = 6.dp
    val thumbSizePx = with(density) { thumbSize.toPx() }
    val horizontalPaddingPx = with(density) { horizontalPadding.toPx() }
    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val maxDragPx = (trackWidthPx - thumbSizePx - horizontalPaddingPx * 2).coerceAtLeast(0f)

    LaunchedEffect(running, maxDragPx) {
        dragOffsetPx = if (running) maxDragPx else 0f
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(66.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(NudiSurfaceRaised)
            .border(1.dp, NudiBorderStrong, RoundedCornerShape(18.dp))
            .onSizeChanged { trackWidthPx = it.width.toFloat() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (running) "Slide left to stop" else "Slide right to start",
            color = NudiMuted,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset((horizontalPaddingPx + dragOffsetPx).roundToInt(), 0) }
                .size(thumbSize)
                .clip(CircleShape)
                .background(NudiBackground)
                .border(1.dp, if (running) NudiAccentSoft else NudiBorder, CircleShape)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        dragOffsetPx = (dragOffsetPx + delta).coerceIn(0f, maxDragPx)
                    },
                    onDragStopped = {
                        val shouldRun = dragOffsetPx > maxDragPx * 0.62f
                        if (shouldRun && !running) {
                            onStart()
                        } else if (!shouldRun && running) {
                            onStop()
                        } else {
                            dragOffsetPx = if (running) maxDragPx else 0f
                        }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            NudiLogoMark(width = 30)
        }
    }
}

@Composable
private fun NudiPrimaryButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = NudiAccent,
            contentColor = NudiBackground,
            disabledContainerColor = NudiBorder,
            disabledContentColor = NudiMuted,
        ),
    ) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = 0.3.sp)
    }
}

@Composable
private fun OutlinedNudiButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = NudiText,
            disabledContentColor = NudiSubtle,
        ),
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ProgressDots(activeIndex: Int, total: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(total) { index ->
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(if (index == activeIndex) 7.dp else 6.dp)
                    .clip(CircleShape)
                    .background(if (index == activeIndex) NudiAccent else NudiBorderStrong),
            )
        }
    }
}

private fun hasPermission(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private fun openOverlaySettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}"),
    )
    context.startActivity(intent)
}

private fun resultUri(context: Context, record: ResultRecord): Uri =
    androidx.core.content.FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        java.io.File(record.filePath),
    )

private fun openResult(context: Context, record: ResultRecord) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(resultUri(context, record), record.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
        )
    }
}

private fun shareResult(context: Context, record: ResultRecord) {
    runCatching {
        context.startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = record.mimeType
                    putExtra(Intent.EXTRA_STREAM, resultUri(context, record))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
                "Share via",
            ),
        )
    }
}

private fun openSarvamDashboard(context: Context) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://dashboard.sarvam.ai/")))
}

private fun openGeminiConsole(context: Context) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
}

private fun openGroqConsole(context: Context) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.groq.com/keys")))
}

private fun openPrivacyPolicy(context: Context) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(context.getString(R.string.privacy_policy_url))))
}

private fun startBubbleService(context: Context) {
    val intent = Intent(context, FloatingBubbleService::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
    } else {
        context.startService(intent)
    }
}

private fun isAccessibilityEnabled(context: Context): Boolean {
    val expected = ComponentName(context, NudiAccessibilityService::class.java).flattenToString()
    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ).orEmpty()
    return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
}
