package com.vxncius.authx
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.autofill.AutofillManager
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.lifecycle.lifecycleScope
import com.vxncius.authx.BuildConfig
import com.vxncius.authx.data.AppDatabase
import com.vxncius.authx.data.VaultItem
import com.vxncius.authx.logic.BiometricHelper
import com.vxncius.authx.ui.*
import com.vxncius.authx.ui.theme.AuthXColors
import com.vxncius.authx.ui.theme.AuthXMaterialTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
val Context.dataStore by preferencesDataStore(name = "settings")
class MainActivity : AppCompatActivity() {
    private lateinit var db: AppDatabase
    private val dbPassphrase = "default_passphrase_for_demo".toByteArray()
    private val isLocked = mutableStateOf(true)
    private val showSplash = mutableStateOf(true)
    private var splashHandled = false
    private var autofillPromptShownForThisLaunch = false
    private val debugSkipBiometricPrompt = true
    private var confirmingDeviceCredential = false
    private var resetBiometricKey = false
    private val deviceCredentialLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        confirmingDeviceCredential = false
        if (result.resultCode != RESULT_OK) {
            finish()
        } else if (resetBiometricKey) {
            resetBiometricKey = false
            runCatching { BiometricHelper.resetUnlockKey() }
                .onSuccess { authenticateUser() }
                .onFailure { unlockError("Não foi possível redefinir o desbloqueio biométrico.") }
        } else {
            unlockApp()
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        confirmingDeviceCredential = savedInstanceState?.getBoolean("confirmingDeviceCredential") == true
        resetBiometricKey = savedInstanceState?.getBoolean("resetBiometricKey") == true
        if (!BuildConfig.DEBUG) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        }
        db = AppDatabase.getDatabase(this, dbPassphrase)
        splashScreen.setKeepOnScreenCondition { false }
        enableEdgeToEdge()
        setupContent()
    }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("confirmingDeviceCredential", confirmingDeviceCredential)
        outState.putBoolean("resetBiometricKey", resetBiometricKey)
    }
    override fun onStart() {
        super.onStart()
        isLocked.value = true
        if (splashHandled) {
            authenticateUser()
        }
    }
    private fun onSplashFinished() {
        if (splashHandled) return
        splashHandled = true
        authenticateUser()
    }
    private fun authenticateUser() {
        if (confirmingDeviceCredential) return
        val skipBiometric = BuildConfig.DEBUG && debugSkipBiometricPrompt
        when {
            skipBiometric -> unlockApp()
            BiometricHelper.canAuthenticate(this) -> BiometricHelper.showPrompt(
                this,
                onSuccess = ::unlockApp,
                onKeyInvalidated = { confirmDeviceCredential(resetKey = true) },
                onError = ::unlockError
            )
            else -> confirmDeviceCredential(resetKey = false)
        }
    }
    @Suppress("DEPRECATION")
    private fun confirmDeviceCredential(resetKey: Boolean) {
        val message = if (resetKey) {
            "A biometria cadastrada mudou. Confirme o bloqueio de tela para redefinir o acesso biométrico."
        } else {
            "Confirme o bloqueio de tela para acessar o AuthX."
        }
        val intent = getSystemService(KeyguardManager::class.java)
            ?.createConfirmDeviceCredentialIntent("AuthX", message)
        if (intent == null) {
            unlockError("Configure um PIN, padrão ou senha no Android para acessar o cofre.")
            return
        }
        resetBiometricKey = resetKey
        confirmingDeviceCredential = true
        deviceCredentialLauncher.launch(intent)
    }
    private fun unlockError(message: String) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()
        finish()
    }
    private fun unlockApp() {
        splashHandled = true
        isLocked.value = false
        showSplash.value = false
    }
    private fun requestAutofillService() {
        val autofillManager = getSystemService(AutofillManager::class.java)
        if (autofillManager != null && !autofillManager.hasEnabledAutofillServices()) {
            val intent = Intent("android.settings.REQUEST_SET_AUTOFILL_SERVICE")
            intent.setData(android.net.Uri.parse("package:$packageName"))
            try {
                startActivity(intent)
            } catch (e: Exception) {
                startActivity(Intent("android.settings.AUTOFILL_SETTINGS"))
            }
        }
    }
    private fun setupContent() {
        setContent {
            val scope = rememberCoroutineScope()
            val homeListState = androidx.compose.foundation.lazy.rememberLazyListState()
            var pressBackTime by remember { mutableStateOf(0L) }
            val context = androidx.compose.ui.platform.LocalContext.current
            AuthXMaterialTheme {
                var currentScreen by remember { mutableStateOf("home") }
                val lightStatusBar = currentScreen == "webview" && !isLocked.value
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = lightStatusBar
                        isAppearanceLightNavigationBars = false
                    }
                }
                Box(
                    modifier = Modifier.fillMaxSize()
                        .background(AuthXColors.BgBase)
                        .navigationBarsPadding()
                        .imePadding()
                        .background(if (lightStatusBar) Color.White else AuthXColors.BgBase)
                        .statusBarsPadding()
                ) {
                    var selectedItemId by remember { mutableStateOf<Int?>(null) }
                    var searchQuery by rememberSaveable { mutableStateOf("") }
                    var webViewUrl by remember { mutableStateOf("") }
                    var webViewTitle by remember { mutableStateOf("") }
                    val items by db.vaultDao().getAllItems().collectAsState(initial = emptyList())
                    val selectedItem = items.find { it.id == selectedItemId }
                    LaunchedEffect(isLocked.value) {
                        if (!isLocked.value && !autofillPromptShownForThisLaunch) {
                            delay(3000)
                            requestAutofillService()
                            autofillPromptShownForThisLaunch = true
                        }
                    }
                    androidx.activity.compose.BackHandler(enabled = currentScreen == "home") {
                        if (System.currentTimeMillis() - pressBackTime < 2000) {
                            (context as android.app.Activity).finish()
                        } else {
                            pressBackTime = System.currentTimeMillis()
                            android.widget.Toast.makeText(context, "Pressione novamente para sair", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        when (currentScreen) {
                            "home" -> HomeScreen(
                                items = items,
                                searchQuery = searchQuery,
                                onSearchQueryChange = { searchQuery = it },
                                onAddClick = { currentScreen = "add" },
                                onSettingsClick = { currentScreen = "settings" },
                                onItemClick = { item ->
                                    selectedItemId = item.id
                                    currentScreen = "detail"
                                },
                                onDeleteItems = { itemsToDelete ->
                                    scope.launch { itemsToDelete.forEach { db.vaultDao().deleteItem(it) } }
                                },
                                onAddCardClick = { currentScreen = "add_card" },
                                onAddAddressClick = { currentScreen = "add_address" },
                                onGeneratePasswordClick = { currentScreen = "generator" },
                                listState = homeListState
                            )
                            "add" -> AddItemScreen(
                                onBack = { currentScreen = "home" },
                                onSave = { item ->
                                    scope.launch {
                                        db.vaultDao().insertItem(item)
                                        currentScreen = "home"
                                    }
                                }
                            )
                            "add_card" -> AddCardScreen(
                                onBack = { currentScreen = "home" },
                                onSave = { item ->
                                    scope.launch {
                                        db.vaultDao().insertItem(item)
                                        currentScreen = "home"
                                    }
                                }
                            )
                            "add_address" -> AddAddressScreen(
                                onBack = { currentScreen = "home" },
                                onSave = { item ->
                                    scope.launch {
                                        db.vaultDao().insertItem(item)
                                        currentScreen = "home"
                                    }
                                }
                            )
                            "generator" -> PasswordGeneratorScreen(
                                onBack = { currentScreen = "home" }
                            )
                            "detail" -> {
                                if (selectedItem != null) {
                                    ItemDetailScreen(
                                        item = selectedItem,
                                        onBack = {
                                            selectedItemId = null
                                            currentScreen = "home"
                                        },
                                        onUpdate = { updatedItem ->
                                            scope.launch {
                                                db.vaultDao().updateItem(updatedItem)
                                            }
                                        },
                                        onDelete = { item ->
                                            scope.launch {
                                                db.vaultDao().deleteItem(item)
                                                selectedItemId = null
                                                currentScreen = "home"
                                            }
                                        }
                                    )
                                } else {
                                    currentScreen = "home"
                                }
                            }
                            "settings" -> SettingsScreen(
                                onBack = { currentScreen = "home" },
                                onImport = { importedItems ->
                                    scope.launch {
                                        importedItems.forEach { db.vaultDao().insertItem(it) }
                                        currentScreen = "home"
                                    }
                                },
                                itemsToExport = items,
                                onNavigateToWebView = { url, title ->
                                    webViewUrl = url
                                    webViewTitle = title
                                    currentScreen = "webview"
                                }
                            )
                            "webview" -> WebViewScreen(
                                url = webViewUrl,
                                title = webViewTitle,
                                onBack = { currentScreen = "settings" }
                            )
                        }
                    }
                    if (isLocked.value) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .blur(20.dp)
                        )
                    }
                    if (showSplash.value) {
                        SplashScreen(onFinished = ::onSplashFinished)
                    }
                }
            }
        }
    }
}

