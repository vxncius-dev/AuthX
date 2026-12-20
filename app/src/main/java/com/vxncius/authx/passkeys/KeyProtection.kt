package com.vxncius.authx.passkeys

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.vxncius.authx.data.Passkey
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class KeyProtection(private val key: (Boolean) -> SecretKey) {
    companion object {
        val device = KeyProtection { create -> deviceKey(create) }
        private const val ALIAS = "authx.passkeys.v1"

        @Synchronized
        private fun deviceKey(create: Boolean): SecretKey {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
            check(create)
            val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build()
            return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply { init(spec) }.generateKey()
        }

    }

    fun seal(record: Passkey, encoded: ByteArray): Passkey {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(true))
        cipher.updateAAD(record.associatedData())
        return record.copy(wrappedKey = cipher.iv + cipher.doFinal(encoded))
    }

    fun <T> withKey(record: Passkey, block: (ByteArray) -> T): T {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, record.wrappedKey, 0, 12))
        cipher.updateAAD(record.associatedData())
        val encoded = cipher.doFinal(record.wrappedKey, 12, record.wrappedKey.size - 12)
        return try { block(encoded) } finally { encoded.fill(0) }
    }
}
