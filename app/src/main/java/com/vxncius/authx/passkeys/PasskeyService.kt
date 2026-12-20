package com.vxncius.authx.passkeys

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import androidx.credentials.exceptions.*
import androidx.credentials.provider.*
import com.vxncius.authx.data.AppDatabase
import java.util.UUID
import kotlinx.coroutines.*

@RequiresApi(34)
internal fun Context.browserHost(info: CallingAppInfo?): String {
    if (info == null) throw SecurityException(DENIED)
    val policy = BrowserPolicy(assets.open("passkey_browsers.json").bufferedReader().use { it.readText() })
    val origin = try { info.getOrigin(policy.json) } catch (_: IllegalStateException) {
        throw SecurityException(DENIED)
    }
    return policy.verify(info.packageName, info.signingInfoCompat.apkContentsSigners.map { it.toByteArray() }, origin)
}

@RequiresApi(34)
class PasskeyService : CredentialProviderService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun pending(host: String, rp: String, id: String? = null): PendingIntent {
        val route = Uri.Builder().scheme("authx").authority("passkey")
            .appendPath(host).appendPath(rp).appendPath(id ?: "create").appendPath(UUID.randomUUID().toString())
        val intent = Intent(this, PasskeyActivity::class.java).setData(route.build())
        // Credential Manager fills the final request into this explicit one-shot intent.
        return PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ONE_SHOT)
    }

    override fun onBeginCreateCredentialRequest(
        request: BeginCreateCredentialRequest, cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginCreateCredentialResponse, CreateCredentialException>
    ) {
        val job = scope.launch {
            try {
                val host = browserHost(request.callingAppInfo)
                require(request is BeginCreatePublicKeyCredentialRequest)
                val web = WebAuthn(request.requestJson, host, true)
                val stored = AppDatabase.getDatabase(this@PasskeyService).vaultDao().forRp(web.rp)
                require(stored.all(web::matches))
                val entry = CreateEntry.Builder("AuthX", pending(host, web.rp)).build()
                if (isActive) callback.onResult(BeginCreateCredentialResponse(listOf(entry)))
            } catch (e: Exception) {
                if (isActive) callback.onError(CreateCredentialUnknownException(
                    if (e is SecurityException) DENIED else "Criação incompatível ou passkey já cadastrada."))
            }
        }
        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    override fun onBeginGetCredentialRequest(
        request: BeginGetCredentialRequest, cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginGetCredentialResponse, GetCredentialException>
    ) {
        val job = scope.launch {
            try {
                val host = browserHost(request.callingAppInfo)
                val dao = AppDatabase.getDatabase(this@PasskeyService).vaultDao()
                val entries = request.beginGetCredentialOptions.filterIsInstance<BeginGetPublicKeyCredentialOption>()
                    .flatMap { option ->
                        val web = WebAuthn(option.requestJson, host, false)
                        dao.forRp(web.rp).filter(web::matches).map { key ->
                            PublicKeyCredentialEntry.Builder(this@PasskeyService, key.username,
                                pending(host, web.rp, key.credentialId), option).build()
                        }
                    }
                if (isActive) callback.onResult(BeginGetCredentialResponse(entries))
            } catch (e: Exception) {
                if (isActive) callback.onError(GetCredentialUnknownException(
                    if (e is SecurityException) DENIED else "Não foi possível consultar as passkeys."))
            }
        }
        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    override fun onClearCredentialStateRequest(
        request: ProviderClearCredentialStateRequest, cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<Void?, ClearCredentialException>
    ) {
        callback.onResult(null)
    }
}
