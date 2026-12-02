package com.bitse.geotreasure.data.account

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.first

private val Context.accountCredentialsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "account_credentials",
)

class AndroidAccountCredentialStore(
    context: Context,
    private val tokenCipher: AccountTokenCipher = AccountTokenCipher(),
) : AccountCredentialStore {
    private val dataStore = context.applicationContext.accountCredentialsDataStore

    override suspend fun read(): StoredAccountCredentials? {
        val prefs = dataStore.data.first()
        val encryptedToken = prefs[TOKEN] ?: return null
        val accountId = prefs[ACCOUNT_ID] ?: return null
        val sessionId = prefs[SESSION_ID] ?: return null
        val token = runCatching { tokenCipher.decrypt(encryptedToken) }.getOrNull() ?: return null
        return StoredAccountCredentials(
            token = token,
            accountId = accountId,
            sessionId = sessionId,
            identityGeneration = prefs[IDENTITY_GENERATION] ?: 0,
            username = prefs[USERNAME],
        )
    }

    override suspend fun write(value: StoredAccountCredentials) {
        val encryptedToken = tokenCipher.encrypt(value.token)
        dataStore.edit { prefs ->
            prefs[TOKEN] = encryptedToken
            prefs[ACCOUNT_ID] = value.accountId
            prefs[SESSION_ID] = value.sessionId
            prefs[IDENTITY_GENERATION] = value.identityGeneration
            value.username?.let { prefs[USERNAME] = it } ?: prefs.remove(USERNAME)
        }
    }

    override suspend fun clear() {
        dataStore.edit { it.clear() }
    }

    private companion object {
        val TOKEN = stringPreferencesKey("encrypted_token")
        val ACCOUNT_ID = stringPreferencesKey("account_id")
        val SESSION_ID = stringPreferencesKey("session_id")
        val IDENTITY_GENERATION = longPreferencesKey("identity_generation")
        val USERNAME = stringPreferencesKey("username")
    }
}

class AccountTokenCipher(
    private val keyAlias: String = "geotreasure.account.token.v1",
) {
    fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val payload = cipher.iv + encrypted
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    fun decrypt(encoded: String): String {
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        require(payload.size > IV_BYTES)
        val iv = payload.copyOfRange(0, IV_BYTES)
        val encrypted = payload.copyOfRange(IV_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(encrypted).toString(Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}
