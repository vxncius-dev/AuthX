package com.vxncius.authx.passkeys

import com.vxncius.authx.logic.AuthxFileCrypto
import com.vxncius.authx.logic.PasskeyBackup
import com.vxncius.authx.data.VaultItem
import javax.crypto.KeyGenerator
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PasskeyTest {
    private val cert = "test browser".toByteArray()
    private val fingerprint = sha256(cert).joinToString(":") { "%02X".format(it) }
    private val policy = BrowserPolicy("""{"apps":[{"type":"android","info":{"package_name":"browser",
        "signatures":[{"build":"release","cert_fingerprint_sha256":"$fingerprint"}]}}]}""")
    private val origin = "https://login.example.org"

    @Test fun allowedBrowser() {
        assertEquals("login.example.org", policy.verify("browser", listOf(cert), origin))
    }

    @Test fun unknownBrowser() {
        assertThrows(SecurityException::class.java) { policy.verify("other", listOf(cert), origin) }
    }

    @Test fun nativeAppWithoutOrigin() {
        assertThrows(SecurityException::class.java) { policy.verify("browser", listOf(cert), null) }
    }

    @Test fun wrongSigningCertificate() {
        assertThrows(SecurityException::class.java) { policy.verify("browser", listOf(byteArrayOf(1)), origin) }
    }

    @Test fun rejectsUnrelatedDomain() {
        assertThrows(IllegalArgumentException::class.java) {
            WebAuthn("""{"rpId":"example.org"}""", "badexample.org", false)
        }
    }

    @Test fun registrationAndAssertionBindHashAndBackupState() {
        val registration = WebAuthn("""{"rp":{"id":"example.org"},"user":{"id":"AQ","name":"test"},
            "pubKeyCredParams":[{"type":"public-key","alg":-7}]}""", "login.example.org", true)
        val hash = sha256("challenge".toByteArray())
        val (key, json) = registration.register(hash) { record, bytes -> record.copy(wrappedKey = bytes.copyOf()) }
        val response = JSONObject(json).getJSONObject("response")
        val publicKey = KeyFactory.getInstance("EC").generatePublic(
            X509EncodedKeySpec(response.getString("publicKey").decode64()))
        val registrationData = response.getString("authenticatorData").decode64()
        assertEquals(0x4d, registrationData[32].toInt())
        assertArrayEquals(registrationData, response.getString("attestationObject").decode64()
            .takeLast(registrationData.size).toByteArray())
        val login = WebAuthn("""{"rpId":"example.org"}""", "login.example.org", false)
        for (backup in listOf(false, true)) {
            val result = login.assertion(key.copy(backedUp = backup), hash, key.wrappedKey)
            val assertion = JSONObject(result).getJSONObject("response")
            val data = assertion.getString("authenticatorData").decode64()
            assertEquals(if (backup) 0x1d else 0x0d, data[32].toInt())
            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(publicKey)
            verifier.update(data + hash)
            assertTrue(verifier.verify(assertion.getString("signature").decode64()))
        }
    }

    @Test fun encryptedV4RestoresIntoDifferentVault() {
        val generator = KeyGenerator.getInstance("AES").apply { init(256) }
        val first = generator.generateKey()
        val second = generator.generateKey()
        val source = KeyProtection { first }
        val target = KeyProtection { second }
        val registration = WebAuthn("""{"rp":{"id":"example.org"},"user":{"id":"AQ","name":"test"},
            "pubKeyCredParams":[{"type":"public-key","alg":-7}]}""", "example.org", true)
        val (key, _) = registration.register(sha256(cert), source::seal)
        val items = listOf(VaultItem(title = "example"))
        val payload = PasskeyBackup.encode(items, listOf(key), source)
        val password = "example".toCharArray()
        val bytes = AuthxFileCrypto.encrypt(payload, password, withPasskeys = true)
        assertEquals(AuthxFileCrypto.AuthxFormat.V4, AuthxFileCrypto.detectFormat(bytes))
        val restored = PasskeyBackup.decode(AuthxFileCrypto.decrypt(bytes, password), target)
        assertEquals(items, restored.items)
        val copy = restored.passkeys.single()
        assertTrue(copy.backedUp)
        assertEquals(key.credentialId, copy.credentialId)
        assertFalse(copy.wrappedKey.contentEquals(key.wrappedKey))
        source.withKey(key) { original ->
            target.withKey(copy) { assertArrayEquals(original, it) }
        }
    }
}
