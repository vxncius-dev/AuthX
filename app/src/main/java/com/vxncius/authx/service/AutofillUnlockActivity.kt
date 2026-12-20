package com.vxncius.authx.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.autofill.Dataset
import android.view.WindowManager
import android.view.autofill.AutofillManager
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.util.UUID

class AutofillUnlockActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setResult(RESULT_CANCELED)
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    @Suppress("DEPRECATION")
                    val dataset = intent.getParcelableExtra<Dataset>(AutofillManager.EXTRA_AUTHENTICATION_RESULT)
                    if (dataset != null) {
                        val response = Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, dataset)
                        if (android.os.Build.VERSION.SDK_INT >= 31) {
                            response.putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT_EPHEMERAL_DATASET, true)
                        }
                        setResult(RESULT_OK, response)
                    }
                    finish()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { finish() }
            })
        if (savedInstanceState == null) prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
            .setTitle("Autorizar preenchimento")
            .setAllowedAuthenticators(if (android.os.Build.VERSION.SDK_INT >= 30)
                Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL else
                Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            .build())
    }

    companion object {
        fun preferences(context: Context) = context.getSharedPreferences("autofill", Context.MODE_PRIVATE)
        const val REQUIRE_AUTH = "require_device_auth"

        fun sender(context: Context, dataset: Dataset): android.content.IntentSender {
            val intent = Intent(context, AutofillUnlockActivity::class.java)
                .setAction(UUID.randomUUID().toString())
                .putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, dataset)
            return PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_IMMUTABLE).intentSender
        }
    }
}
