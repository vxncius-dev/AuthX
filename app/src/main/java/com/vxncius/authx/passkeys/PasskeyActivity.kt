package com.vxncius.authx.passkeys

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.credentials.*
import androidx.credentials.exceptions.*
import androidx.credentials.provider.PendingIntentHandler
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.vxncius.authx.data.AppDatabase
import kotlinx.coroutines.*

@RequiresApi(34)
class PasskeyActivity : FragmentActivity() {
    private lateinit var web: WebAuthn
    private lateinit var hash: ByteArray
    private val route get() = requireNotNull(intent.data).pathSegments
    private val creating get() = route[2] == "create"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setResult(RESULT_CANCELED)
        try {
            val host: String
            if (creating) {
                val request = requireNotNull(PendingIntentHandler.retrieveProviderCreateCredentialRequest(intent))
                host = browserHost(request.callingAppInfo)
                val option = request.callingRequest as CreatePublicKeyCredentialRequest
                web = WebAuthn(option.requestJson, host, true)
                hash = requireNotNull(option.clientDataHash)
            } else {
                val request = requireNotNull(PendingIntentHandler.retrieveProviderGetCredentialRequest(intent))
                host = browserHost(request.callingAppInfo)
                val option = request.credentialOptions.filterIsInstance<GetPublicKeyCredentialOption>().single()
                web = WebAuthn(option.requestJson, host, false)
                hash = requireNotNull(option.clientDataHash)
            }
            require(host == route[0] && web.rp == route[1] && hash.size == 32)
        } catch (e: Exception) {
            fail(if (e is SecurityException) DENIED else "Solicitação de passkey inválida.")
            return
        }
        val prompt = BiometricPrompt(this, mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = fail(errString)
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                lifecycleScope.launch {
                    try {
                        val response = withContext(Dispatchers.IO) { complete() }
                        setResult(RESULT_OK, response)
                        finish()
                    } catch (_: Exception) {
                        fail("Não foi possível concluir a operação com a passkey.")
                    }
                }
            }
        })
        if (savedInstanceState == null) {
            prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
                .setTitle(if (creating) "Criar passkey" else "Usar passkey")
                .setSubtitle(web.rp).setAllowedAuthenticators(BIOMETRIC_STRONG)
                .setNegativeButtonText("Cancelar").build())
        }
    }

    private suspend fun complete(): Intent {
        val dao = AppDatabase.getDatabase(this).vaultDao()
        val records = dao.forRp(web.rp)
        val response = Intent()
        if (creating) {
            require(records.all(web::matches))
            val (key, json) = web.register(hash, KeyProtection.device::seal)
            PendingIntentHandler.setCreateCredentialResponse(response, CreatePublicKeyCredentialResponse(json))
            dao.createPasskey(key)
        } else {
            val key = records.single { it.credentialId == route[2] && web.matches(it) }
            val json = KeyProtection.device.withKey(key) { web.assertion(key, hash, it) }
            PendingIntentHandler.setGetCredentialResponse(response, GetCredentialResponse(PublicKeyCredential(json)))
        }
        return response
    }

    private fun fail(message: CharSequence) {
        val error = Intent()
        if (creating) PendingIntentHandler.setCreateCredentialException(error, CreateCredentialUnknownException(message))
        else PendingIntentHandler.setGetCredentialException(error, GetCredentialUnknownException(message))
        setResult(RESULT_OK, error)
        finish()
    }
}
