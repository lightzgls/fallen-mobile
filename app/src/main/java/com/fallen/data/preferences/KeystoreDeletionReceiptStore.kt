package com.fallen.data.preferences

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.fallen.domain.model.DeletionReceipt
import com.fallen.domain.port.DeletionReceiptStore
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

/** Keeps the pending deletion receipt encrypted with a key in the Android keystore. */
internal class KeystoreDeletionReceiptStore(context: Context) : DeletionReceiptStore {
    private val prefs = PreferencesFile.get(context, FILE)

    override fun read(): DeletionReceipt? {
        val saved = prefs.string("receipt") ?: return null
        val bytes = Base64.decode(saved, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(transformation)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        val json = JSONObject(cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString())
        return DeletionReceipt(json.getString("uid"), json.getString("jobId"), json.getString("token"), json.getBoolean("accepted"))
    }

    override suspend fun save(receipt: DeletionReceipt) {
        val json = JSONObject()
            .put("uid", receipt.uid)
            .put("jobId", receipt.jobId)
            .put("token", receipt.statusToken)
            .put("accepted", receipt.accepted)
        val cipher = Cipher.getInstance(transformation)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encoded = Base64.encodeToString(cipher.iv + cipher.doFinal(json.toString().encodeToByteArray()), Base64.NO_WRAP)
        prefs.commit { put("receipt", encoded) }
    }

    override suspend fun clear() {
        prefs.commit { remove("receipt") }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore")
        store.load(null)
        (store.getKey(keyName, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(keyName, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    companion object {
        const val FILE = "account_deletion"
        private const val keyName = "fallen-deletion"
        private const val transformation = "AES/GCM/NoPadding"
    }
}
