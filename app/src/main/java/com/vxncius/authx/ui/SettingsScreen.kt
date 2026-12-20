package com.vxncius.authx.ui

import com.vxncius.authx.service.AutofillUnlockActivity
import androidx.compose.foundation.selection.toggleable
import android.content.Intent
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.view.autofill.AutofillManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.annotation.DrawableRes
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import com.vxncius.authx.R
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vxncius.authx.data.VaultItem
import com.vxncius.authx.logic.AuthxFileCrypto
import com.vxncius.authx.logic.AuthxFileCrypto.ImportResult
import com.vxncius.authx.logic.CsvHandler
import com.vxncius.authx.logic.ImportValidator
import com.vxncius.authx.ui.theme.AuthXColors
import com.vxncius.authx.ui.theme.Poppins

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onImport: suspend (List<VaultItem>, List<com.vxncius.authx.data.Passkey>) -> Int,
    itemsToExport: List<VaultItem>,
    onOpenDocument: (String, String) -> Unit
) {
    BackHandler(onBack = onBack)
    SettingsDrawerContent(
        onImport = onImport,
        itemsToExport = itemsToExport,
        onOpenDocument = onOpenDocument
    )
}

@Composable
fun SettingsDrawerContent(
    onImport: suspend (List<VaultItem>, List<com.vxncius.authx.data.Passkey>) -> Int,
    itemsToExport: List<VaultItem>,
    onOpenDocument: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val versionName = remember {
        getAppVersionName(context.packageManager, context.packageName)
    }

    var exportDialogVisible by remember { mutableStateOf(false) }
    var importDialogVisible by remember { mutableStateOf(false) }
    var pendingExportPassword by remember { mutableStateOf<CharArray?>(null) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var testBackup by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val password = pendingExportPassword
        pendingExportPassword = null
        if (uri == null) password?.fill('\u0000')
        if (uri != null && password != null) scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val exported = withContext(Dispatchers.IO) {
                    CsvHandler.exportToAuthx(context, uri, itemsToExport, password)
                }
                    val message = if (exported) {
                        "Backup criptografado salvo com sucesso"
                    } else {
                        "Falha ao salvar o backup criptografado"
                    }
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            } finally {
                password.fill('\u0000')
            }
        }
    }

    val performImport: (Uri, CharArray?) -> Unit = { uri, password ->
        val testing = testBackup
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = try {
                withContext(Dispatchers.IO) { CsvHandler.importFromAuthx(context, uri, password) }
            } finally {
                password?.fill('\u0000')
            }
            when (result) {
                is ImportResult.Success -> {
                    if (testing) {
                        Toast.makeText(context, "Backup válido.", Toast.LENGTH_LONG).show()
                    } else {
                        val unique = ImportValidator.deduplicate(result.items, itemsToExport)
                        val skipped = result.items.size - unique.size
                        val restored = try {
                            onImport(unique, result.passkeys)
                        } catch (_: Exception) {
                            Toast.makeText(context, "Falha ao restaurar o cofre.", Toast.LENGTH_LONG).show()
                            return@launch
                        }
                        val suffix = if (skipped > 0) " ($skipped duplicada(s) ignorada(s))" else ""
                        Toast.makeText(
                            context,
                            "${unique.size} item(ns) e $restored passkey(s) restaurados$suffix",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                ImportResult.WrongPassword ->
                    Toast.makeText(context, "Senha incorreta ou backup corrompido.", Toast.LENGTH_LONG).show()
                ImportResult.InvalidFile ->
                    Toast.makeText(context, "Arquivo AUTHX inválido ou corrompido.", Toast.LENGTH_LONG).show()
                ImportResult.UnsupportedVersion ->
                    Toast.makeText(context, "A versão deste arquivo de backup não é suportada.", Toast.LENGTH_LONG).show()
                ImportResult.LegacyKeyMissing ->
                    Toast.makeText(
                        context,
                        "Este backup foi criado por uma instalação antiga do AuthX e não pode ser recuperado nesta instalação.",
                        Toast.LENGTH_LONG
                    ).show()
                ImportResult.IoError ->
                    Toast.makeText(context, "Falha ao ler o arquivo de backup.", Toast.LENGTH_LONG).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            when (val format = CsvHandler.detectFormat(context, it)) {
                AuthxFileCrypto.AuthxFormat.V4, AuthxFileCrypto.AuthxFormat.V3, AuthxFileCrypto.AuthxFormat.V2 -> {
                    pendingImportUri = it
                    importDialogVisible = true
                }
                AuthxFileCrypto.AuthxFormat.V1,
                AuthxFileCrypto.AuthxFormat.CSV -> {
                    if (testBackup && format == AuthxFileCrypto.AuthxFormat.CSV) {
                        Toast.makeText(context, "Selecione um backup criptografado .authx.", Toast.LENGTH_LONG).show()
                    } else {
                        performImport(it, null)
                    }
                }
                AuthxFileCrypto.AuthxFormat.UNSUPPORTED ->
                    Toast.makeText(context, "A versão deste arquivo de backup não é suportada.", Toast.LENGTH_LONG).show()
                AuthxFileCrypto.AuthxFormat.INVALID ->
                    Toast.makeText(context, "Arquivo AUTHX inválido ou corrompido.", Toast.LENGTH_LONG).show()
            }
        }
    }

    val autofillManager = context.getSystemService(AutofillManager::class.java)
    val isDefaultProvider = autofillManager?.hasEnabledAutofillServices() == true

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AuthXColors.BgBase)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(bottom = 110.dp)
        ) {
            AuthXHeader("Configurações")
            SettingsGroupTitle("PREENCHIMENTO AUTOMÁTICO", topPadding = 4.dp)
            SettingsLinkRow(
                title = if (isDefaultProvider) "Preenchimento automático ativo" else "Ativar preenchimento automático",
                icon = R.drawable.md_vpn_key,
                enabled = !isDefaultProvider,
                onClick = {
                    if (!isDefaultProvider) {
                        val requestIntent = Intent("android.settings.REQUEST_SET_AUTOFILL_SERVICE").apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        runCatching { context.startActivity(requestIntent) }
                            .onFailure {
                                context.startActivity(Intent("android.settings.AUTOFILL_SETTINGS"))
                            }
                    }
                }
            )

            val prefs = remember(context) { AutofillUnlockActivity.preferences(context) }
            var requireAuth by remember { mutableStateOf(prefs.getBoolean(AutofillUnlockActivity.REQUIRE_AUTH, false)) }
            Row(
                Modifier.fillMaxWidth().toggleable(value = requireAuth, role = androidx.compose.ui.semantics.Role.Switch) {
                    prefs.edit().putBoolean(AutofillUnlockActivity.REQUIRE_AUTH, it).apply()
                    requireAuth = it
                }.padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(painterResource(R.drawable.md_fingerprint), null, tint = AuthXColors.TextSecondary)
                Spacer(Modifier.width(16.dp))
                Text("Autenticar para preencher", modifier = Modifier.weight(1f), fontSize = 15.sp, color = AuthXColors.TextPrimary)
                androidx.compose.material3.Switch(checked = requireAuth, onCheckedChange = null)
            }

            SettingsGroupTitle("BACKUP")
            SettingsLinkRow(
                title = "Importar arquivo",
                icon = R.drawable.md_file_download
            ) {
                testBackup = false
                importLauncher.launch(
                    arrayOf(
                        "application/octet-stream",
                        "text/comma-separated-values",
                        "text/csv",
                        "application/csv",
                        "text/*"
                    )
                )
            }

            SettingsLinkRow(
                title = "Testar backup",
                icon = R.drawable.md_find_in_page
            ) {
                testBackup = true
                importLauncher.launch(arrayOf("*/*"))
            }

            SettingsLinkRow(
                title = "Exportar arquivo",
                icon = R.drawable.md_file_upload
            ) {
                exportDialogVisible = true
            }

            SettingsGroupTitle("LEGAL E PROJETO")
            SettingsLinkRow("Página do projeto", icon = R.drawable.md_link) {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://vxncius.com/authx/")))
            }

            SettingsLinkRow("Termos e condições", icon = R.drawable.md_description) {
                onOpenDocument(
                    "terms.txt",
                    "Termos e condições"
                )
            }

            SettingsLinkRow("Privacidade", icon = R.drawable.md_lock) {
                onOpenDocument(
                    "privacy.txt",
                    "Privacidade"
                )
            }

            SettingsLinkRow("Enviar feedback", icon = R.drawable.md_bug_report) {
                val intent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse(
                        "mailto:vxncius@hotmail.com?subject=${
                            Uri.encode("Feedback AuthX")
                        }"
                    )
                    putExtra(Intent.EXTRA_SUBJECT, "Feedback AuthX")
                    putExtra(Intent.EXTRA_TEXT, "Conta pra mim o que posso melhorar no app:\n\n")
                }
                runCatching { context.startActivity(intent) }
            }

            SettingsLinkRow("Portfólio", icon = R.drawable.md_code) {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://vxncius.com"))
                runCatching { context.startActivity(intent) }
            }
            SettingsLinkRow("Licença", icon = R.drawable.md_article) {
                onOpenDocument("license.txt", "Licença")
            }

        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(AuthXColors.BgBase)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Versão $versionName - AuthX",
                color = AuthXColors.TextSecondary,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 11.sp
                ),
                fontFamily = Poppins,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Copyright © 2026 Vxncius - Todos os direitos reservados.",
                color = AuthXColors.TextTertiary.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 10.sp
                ),
                fontFamily = Poppins,
                textAlign = TextAlign.Center
            )
        }
    }

    if (exportDialogVisible) {
        ExportPasswordDialog(
            onConfirm = { password ->
                exportDialogVisible = false
                pendingExportPassword = password
                exportLauncher.launch("authx_backup.authx")
            },
            onDismiss = { exportDialogVisible = false }
        )
    }

    if (importDialogVisible) {
        ImportPasswordDialog(
            testing = testBackup,
            onConfirm = { password ->
                importDialogVisible = false
                val uri = pendingImportUri
                pendingImportUri = null
                if (uri != null) performImport(uri, password) else password.fill('\u0000')
            },
            onDismiss = {
                importDialogVisible = false
                pendingImportUri = null
            }
        )
    }
}

private fun getAppVersionName(
    packageManager: PackageManager,
    packageName: String
): String {
    return runCatching {
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
        packageInfo.versionName ?: com.vxncius.authx.BuildConfig.VERSION_NAME
    }.getOrDefault(com.vxncius.authx.BuildConfig.VERSION_NAME)
}

@Composable
private fun SettingsGroupTitle(title: String, topPadding: androidx.compose.ui.unit.Dp = 20.dp) {
    Text(
        text = title,
        modifier = Modifier.padding(start = 20.dp, top = topPadding, bottom = 6.dp),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = AuthXColors.TextSecondary
    )
}

@Composable
private fun SettingsLinkRow(
    title: String,
    @DrawableRes icon: Int,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = AuthXColors.TextSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        Text(title, fontSize = 15.sp, style = MaterialTheme.typography.bodyLarge, color = AuthXColors.TextPrimary)
    }
}

@Composable
private fun PasswordVisibilityIcon(
    visible: Boolean,
    onToggle: () -> Unit
) {
    IconButton(onClick = onToggle) {
        Icon(
            painter = painterResource(if (visible) R.drawable.md_visibility_off else R.drawable.md_visibility),
            contentDescription = if (visible) "Ocultar senha" else "Mostrar senha",
            tint = AuthXColors.TextSecondary
        )
    }
}

@Composable
private fun ExportPasswordDialog(
    onConfirm: (CharArray) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Criar backup criptografado") },
        text = {
            Column {
                Text(
                    text = "Esta senha protege o arquivo de backup. Se você esquecê-la, o AuthX não poderá recuperar o conteúdo.",
                    color = AuthXColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        error = null
                    },
                    label = { Text("Senha") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = { PasswordVisibilityIcon(showPassword) { showPassword = !showPassword } }
                )
                val strength = when {
                    password.length < 12 -> "Curta · mínimo de 12 caracteres"
                    password.toSet().size < 6 -> "Fraca · poucos caracteres diferentes"
                    password.length < 20 -> "Moderada"
                    else -> "Alta"
                }
                Text("Força estimada: $strength", style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        error = null
                    },
                    label = { Text("Confirmar senha") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = { PasswordVisibilityIcon(showPassword) { showPassword = !showPassword } }
                )
                if (error != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = error!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    password.isBlank() || password.length < 12 -> error = "Use pelo menos 12 caracteres."
                    password != confirmPassword -> error = "As senhas não coincidem."
                    else -> {
                        val passwordChars = password.toCharArray()
                        password = ""
                        confirmPassword = ""
                        onConfirm(passwordChars)
                    }
                }
            }) {
                Text("Exportar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun ImportPasswordDialog(
    testing: Boolean,
    onConfirm: (CharArray) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (testing) "Testar backup" else "Restaurar backup") },
        text = {
            Column {
                Text(
                    text = "Digite a senha usada para proteger este arquivo de backup.",
                    color = AuthXColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        error = null
                    },
                    label = { Text("Senha") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = { PasswordVisibilityIcon(showPassword) { showPassword = !showPassword } }
                )
                if (error != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = error!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (password.isBlank()) {
                    error = "A senha não pode estar vazia."
                } else {
                    val passwordChars = password.toCharArray()
                    password = ""
                    onConfirm(passwordChars)
                }
            }) {
                Text(if (testing) "Testar" else "Importar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
