package com.vxncius.authx.passkeys

import com.vxncius.authx.data.Passkey
import java.io.ByteArrayOutputStream
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import org.json.JSONObject

internal fun ByteArray.url64(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(this)
internal fun String.decode64(): ByteArray = Base64.getUrlDecoder().decode(this)

internal class WebAuthn(json: String, host: String, val creating: Boolean) {
    private val request = JSONObject(json)
    val rp = if (creating) request.getJSONObject("rp").optString("id", host) else request.optString("rpId", host)
    private val ids = request.optJSONArray(if (creating) "excludeCredentials" else "allowCredentials")
        ?.objects()?.map { it.getString("id").decode64().url64() }.orEmpty()

    init {
        require(rp.isNotBlank() && '.' in rp && !rp.startsWith('.') && !rp.endsWith('.') &&
            (host == rp || host.endsWith(".$rp")))
        if (creating) {
            require(request.getJSONArray("pubKeyCredParams").objects().any {
                it.getString("type") == "public-key" && it.getInt("alg") == -7
            })
            require(request.optJSONObject("authenticatorSelection")?.optString("authenticatorAttachment") != "cross-platform")
        }
    }

    fun matches(key: Passkey): Boolean = key.rpId == rp && (if (creating) key.credentialId !in ids
        else ids.isEmpty() || key.credentialId in ids)

    fun register(hash: ByteArray, seal: (Passkey, ByteArray) -> Passkey): Pair<Passkey, String> {
        require(creating && hash.size == 32)
        val user = request.getJSONObject("user")
        val handle = user.getString("id").decode64()
        require(handle.size in 1..64)
        val name = user.getString("name")
        require(name.isNotBlank() && name.length <= 512)
        val id = ByteArray(32).also(SecureRandom()::nextBytes)
        val pair = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
        val raw = pair.private.encoded
        val record = try {
            seal(Passkey(id.url64(), rp, handle.url64(), name, byteArrayOf()), raw)
        } finally { raw.fill(0) }
        val point = (pair.public as ECPublicKey).w
        // COSE EC2, alg ES256, curve P-256. Each coordinate is an unsigned 32-byte integer.
        val cose = cbor {
            writeHex("a5010203262001215820")
            write((ByteArray(32) + point.affineX.toByteArray()).takeLast(32).toByteArray())
            writeHex("225820")
            write((ByteArray(32) + point.affineY.toByteArray()).takeLast(32).toByteArray())
        }
        val data = authData(false) + ByteArray(16) + byteArrayOf(0, 32) + id + cose
        val attestation = cbor {
            // {fmt: none, attStmt: {}, authData: bstr}
            writeHex("a363666d74646e6f6e656761747453746d74a068617574684461746158")
            write(data.size)
            write(data)
        }
        val response = JSONObject().put("attestationObject", attestation.url64())
            .put("authenticatorData", data.url64()).put("publicKey", pair.public.encoded.url64())
            .put("publicKeyAlgorithm", -7).put("transports", org.json.JSONArray().put("internal"))
        return record to result(record, response)
    }

    fun assertion(key: Passkey, hash: ByteArray, encoded: ByteArray): String {
        require(!creating && matches(key) && hash.size == 32)
        val data = authData(key.backedUp)
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(encoded)))
        signer.update(data)
        signer.update(hash)
        return result(key, JSONObject().put("authenticatorData", data.url64())
            .put("signature", signer.sign().url64()).put("userHandle", key.userHandle))
    }

    private fun authData(backedUp: Boolean): ByteArray {
        // UP, UV and BE. BS only after export/restore. AT only for registration.
        var flags = 0x0d
        if (backedUp) flags = flags or 0x10
        if (creating) flags = flags or 0x40
        return sha256(rp.toByteArray()) + byteArrayOf(flags.toByte(), 0, 0, 0, 0)
    }

    private fun result(key: Passkey, response: JSONObject): String =
        JSONObject().put("id", key.credentialId).put("rawId", key.credentialId)
            .put("type", "public-key").put("authenticatorAttachment", "platform")
            // The privileged browser supplies the real client data and sends us its hash.
            .put("clientExtensionResults", JSONObject())
            .put("response", response.put("clientDataJSON", "")).toString()

    private fun cbor(block: ByteArrayOutputStream.() -> Unit) = ByteArrayOutputStream().apply(block).toByteArray()
    private fun ByteArrayOutputStream.writeHex(hex: String) {
        hex.chunked(2).forEach { write(it.toInt(16)) }
    }
}
