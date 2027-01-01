package io.github.mimimimineko.luma.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import io.github.mimimimineko.luma.model.Defaults
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.model.Source
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.SerializationException

/** 配置と設定は1つの JSON にまとめて持つ。後からブラウザ経由で読み書きするときも同じ形を使う。 */
object ConfigSerializer : Serializer<LumaConfig> {
    override val defaultValue get() = LumaConfig()

    override suspend fun readFrom(input: InputStream): LumaConfig = try {
        LumaJson.decodeFromString<LumaConfig>(input.readBytes().decodeToString()).let { it.copy(board = Defaults.renew(it.board)) }
    } catch (e: SerializationException) {
        throw CorruptionException("設定ファイルを読めません", e)
    }

    override suspend fun writeTo(t: LumaConfig, output: OutputStream) {
        output.write(LumaJson.encodeToString(t).encodeToByteArray())
    }
}

fun configStore(context: Context): DataStore<LumaConfig> = DataStoreFactory.create(
    serializer = ConfigSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { LumaConfig() },
    produceFile = { context.dataStoreFile("luma.json") },
)

interface SecretStore {
    fun token(name: String): String?
    fun setToken(name: String, token: String)
    fun token(source: Source) = token(source.name)
    fun setToken(source: Source, token: String) = setToken(source.name, token)
}

/** トークンは端末の Keystore にある鍵で暗号化して保存する。 */
class KeystoreSecretStore(context: Context) : SecretStore {
    private val prefs = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)

    override fun token(name: String): String? {
        val stored = prefs.getString(name, null) ?: return null
        return try {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_SIZE))
            cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE).decodeToString()
        } catch (e: GeneralSecurityException) {
            // 鍵が失われたときは、入れ直してもらうしかない。
            null
        }
    }

    override fun setToken(name: String, token: String) {
        if (token.isBlank()) {
            prefs.edit().remove(name).apply()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val bytes = cipher.iv + cipher.doFinal(token.trim().encodeToByteArray())
        prefs.edit().putString(name, Base64.encodeToString(bytes, Base64.NO_WRAP)).apply()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "luma-tokens"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
    }
}
