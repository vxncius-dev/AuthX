package com.vxncius.authx.passkeys

import java.net.URI
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

internal const val DENIED = "Passkeys disponíveis apenas em navegadores autorizados. Apps nativos não são suportados."

internal fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

internal class BrowserPolicy(val json: String) {
    private val browsers = JSONObject(json).getJSONArray("apps").objects().associate { app ->
        val info = app.getJSONObject("info")
        info.getString("package_name") to info.getJSONArray("signatures").objects()
            .filter { it.getString("build") == "release" }
            .map { it.getString("cert_fingerprint_sha256") }.toSet()
    }

    fun verify(pkg: String, certificates: List<ByteArray>, origin: String?): String {
        // Fase 2: validar Digital Asset Links para apps nativos antes de permitir origem ausente.
        val allowed = browsers[pkg] ?: throw SecurityException(DENIED)
        if (origin == null || certificates.isEmpty()) throw SecurityException(DENIED)
        for (certificate in certificates) {
            val fingerprint = sha256(certificate).joinToString(":") { "%02X".format(it) }
            if (fingerprint !in allowed) throw SecurityException(DENIED)
        }
        val uri = URI(origin)
        require(uri.scheme == "https" && uri.host != null && uri.rawUserInfo == null &&
            uri.rawPath.isEmpty() && uri.rawQuery == null && uri.rawFragment == null)
        return uri.host.lowercase()
    }
}

internal fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)
