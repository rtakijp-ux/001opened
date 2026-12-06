package com.okamejiiya.watashirhythm.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Saves the app state encrypted with an AES key kept in the Android Keystore (the key never leaves secure hardware
 * on phones that have it). File layout: 1 byte IV length, IV, AES-GCM ciphertext.
 */
class SecureStore(private val context: Context) {
    private val file get() = File(context.filesDir, "state.bin")
    private val tmp get() = File(context.filesDir, "state.bin.tmp")

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun read(): String? {
        if (!file.exists()) return null
        return try {
            val bytes = file.readBytes()
            val ivLen = bytes[0].toInt()
            val iv = bytes.copyOfRange(1, 1 + ivLen)
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(bytes, 1 + ivLen, bytes.size - 1 - ivLen), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.w(TAG, "could not read state; keeping a copy aside", e)
            file.copyTo(File(context.filesDir, "state.broken.bin"), overwrite = true)
            null
        }
    }

    fun write(text: String) {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val body = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        tmp.outputStream().use { out ->
            out.write(iv.size)
            out.write(iv)
            out.write(body)
        }
        if (!tmp.renameTo(file)) {
            file.delete(); tmp.renameTo(file)
        }
    }

    fun deleteAll() {
        file.delete(); tmp.delete()
        File(context.filesDir, "state.broken.bin").delete()
    }

    private companion object {
        const val TAG = "SecureStore"
        const val ALIAS = "watashirhythm_state"
        const val TRANSFORM = "AES/GCM/NoPadding"
    }
}
