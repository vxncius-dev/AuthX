package com.vxncius.authx.logic

import com.vxncius.authx.data.Passkey
import com.vxncius.authx.data.VaultItem
import com.vxncius.authx.passkeys.KeyProtection
import java.io.*
import java.security.KeyFactory
import java.security.interfaces.ECPrivateKey
import java.security.spec.PKCS8EncodedKeySpec

// V4 stores framed records before the existing CSV, all inside the authenticated envelope.
internal object PasskeyBackup {
    fun encode(items: List<VaultItem>, records: List<Passkey>, protection: KeyProtection = KeyProtection.device): ByteArray {
        val output = ByteArrayOutputStream()
        DataOutputStream(output).use { stream ->
            stream.writeInt(records.size)
            for (record in records) {
                stream.write(record.associatedData())
                protection.withKey(record) {
                    stream.writeInt(it.size)
                    stream.write(it)
                }
            }
            stream.write(AuthxFileCrypto.buildCsv(items).toByteArray())
        }
        return output.toByteArray()
    }

    fun decode(data: ByteArray, protection: KeyProtection = KeyProtection.device): AuthxFileCrypto.ImportResult.Success {
        val stream = DataInputStream(ByteArrayInputStream(data))
        val count = stream.readInt()
        require(count in 1..data.size / 64)
        val records = List(count) {
            val record = Passkey(stream.readUTF(), stream.readUTF(), stream.readUTF(), stream.readUTF(),
                byteArrayOf(), backedUp = true)
            require(record.credentialId.matches(Regex("[A-Za-z0-9_-]{43}")))
            require(record.username.isNotBlank() && record.rpId.isNotBlank())
            val size = stream.readInt()
            require(size in 1..1024)
            val bytes = ByteArray(size)
            try {
                stream.readFully(bytes)
                val key = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(bytes)) as ECPrivateKey
                require(key.params.curve.field.fieldSize == 256)
                protection.seal(record, bytes)
            } finally { bytes.fill(0) }
        }
        val csv = stream.readBytes().toString(Charsets.UTF_8)
        return AuthxFileCrypto.ImportResult.Success(AuthxFileCrypto.parseCsv(csv), records)
    }
}
