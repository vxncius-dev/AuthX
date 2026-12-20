package com.vxncius.authx.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

@Entity(tableName = "passkeys")
data class Passkey(
    @PrimaryKey val credentialId: String,
    val rpId: String,
    val userHandle: String,
    val username: String,
    val wrappedKey: ByteArray,
    val backedUp: Boolean = false
) {
    fun associatedData(): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use {
            it.writeUTF(credentialId)
            it.writeUTF(rpId)
            it.writeUTF(userHandle)
            it.writeUTF(username)
        }
        return bytes.toByteArray()
    }
}
