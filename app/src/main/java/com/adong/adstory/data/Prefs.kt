package com.adong.adstory.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.adong.adstory.writing.codec
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

@Serializable
data class Server(val base: String = "", val model: String = "", val key: String = "") {
    val ready
        get() = base.isNotBlank() && model.isNotBlank()
}

@Serializable
data class Settings(
    val writer: Server = Server(),
    val search: Server = Server(),
    val reduce: Boolean = false,
    val font: Int = 17,
    val appearance: String = "跟随系统",
)

private val Context.store by preferencesDataStore("adstory")

class Prefs(private val context: Context) {
    private val setting = stringPreferencesKey("settings")
    private val alias = "adstory-local-credentials"

    private fun key() =
        KeyStore.getInstance("AndroidKeyStore").run {
            load(null)
            getKey(alias, null)
                ?: KeyGenerator.getInstance("AES", "AndroidKeyStore")
                    .apply {
                        init(
                            KeyGenParameterSpec.Builder(
                                    alias,
                                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                                )
                                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                                .build()
                        )
                    }
                    .generateKey()
        }

    private fun String.encrypt(): String {
        if (isBlank()) return ""
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(c.iv + c.doFinal(toByteArray()), Base64.NO_WRAP)
    }

    private fun String.decrypt(): String {
        if (isBlank()) return ""
        val bytes = Base64.decode(this, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        return c.doFinal(bytes.copyOfRange(12, bytes.size)).decodeToString()
    }

    suspend fun load(): Settings =
        withContext(Dispatchers.IO) {
            val raw = context.store.data.first()[setting] ?: return@withContext Settings()
            val p = codec.decodeFromString<Settings>(raw)
            p.copy(
                writer = p.writer.copy(key = p.writer.key.decrypt()),
                search = p.search.copy(key = p.search.key.decrypt()),
            )
        }

    suspend fun save(s: Settings) =
        withContext(Dispatchers.IO) {
            val stored =
                s.copy(
                    writer = s.writer.copy(key = s.writer.key.encrypt()),
                    search = s.search.copy(key = s.search.key.encrypt()),
                )
            context.store.edit { it[setting] = codec.encodeToString(stored) }
        }
}
