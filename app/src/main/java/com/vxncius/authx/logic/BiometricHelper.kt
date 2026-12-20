package com.vxncius.authx.logic
import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.appcompat.app.AppCompatActivity
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

object BiometricHelper {
    private const val ALIAS = "authx_biometric_unlock"
    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun resetUnlockKey() = keyStore().deleteEntry(ALIAS)

    private fun generateKey(strongBox: Boolean): SecretKey {
        val parameters = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= 28 && strongBox) parameters.setIsStrongBoxBacked(true)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(parameters.build())
            generateKey()
        }
    }

    fun canAuthenticate(context: Context): Boolean {
        val biometricManager = BiometricManager.from(context)
        return biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }
    fun showPrompt(
        activity: AppCompatActivity,
        onSuccess: () -> Unit,
        onKeyInvalidated: () -> Unit,
        onError: (String) -> Unit
    ) {
        val cipher = try {
            val key = keyStore().getKey(ALIAS, null) as? SecretKey ?: try {
                generateKey(true)
            } catch (e: StrongBoxUnavailableException) {
                generateKey(false)
            }
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            onKeyInvalidated()
            return
        } catch (e: Exception) {
            onError("Não foi possível preparar o desbloqueio biométrico.")
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val biometricPrompt = BiometricPrompt(activity, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    try {
                        val authenticated = result.cryptoObject?.cipher
                            ?: throw GeneralSecurityException()
                        authenticated.doFinal(byteArrayOf(1))
                        onSuccess()
                    } catch (e: GeneralSecurityException) {
                        onError("Não foi possível confirmar o desbloqueio biométrico.")
                    }
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errString.toString())
                }
            })
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("AuthX")
            .setSubtitle("Autentique-se para acessar seus códigos")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButtonText("Cancelar")
            .build()
        biometricPrompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
    }
}

