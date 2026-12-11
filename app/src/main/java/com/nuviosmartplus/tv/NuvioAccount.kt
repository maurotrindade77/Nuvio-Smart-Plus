package com.nuviosmartplus.tv

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val Api = "https://api.nuvio.tv"
// Public client key documented at https://nuvio.tv/docs/server-api.
private const val PublishableKey = "sb_publishable_1Clq8rlTVACkdcZuqr6_AD__xUUC_EN"
private const val KeyAlias = "nuvio-account-session"

internal data class NuvioProfile(
    val index: Int,
    val name: String,
    val usesPrimaryAddons: Boolean,
    val pinEnabled: Boolean,
)

internal data class NuvioAddon(val id: String, val name: String, val url: String)
internal class SignInRequired : IOException()
internal class ResponseError(val status: Int) : IOException()

internal class NuvioAccount(context: Context) {
    private val store = SessionStore(context)
    private val lock = Mutex()
    private var session: NuvioSession? = null

    suspend fun restore(): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            session = store.load()
            session != null
        }
    }

    suspend fun signIn(email: String, password: String) = withContext(Dispatchers.IO) {
        lock.withLock {
            val credentials = JSONObject().put("email", email.trim()).put("password", password)
            val signedIn = tokenRequest("password", credentials, fallbackUser = null)
            store.save(signedIn)
            session = signedIn
        }
    }

    suspend fun profiles(): List<NuvioProfile> {
        val response = authenticated { signedIn ->
            apiRequest("/rest/v1/rpc/sync_pull_profiles", signedIn.access, method = "POST")
        }
        return parseProfiles(JSONArray(response))
    }

    suspend fun addons(profile: NuvioProfile): List<NuvioAddon> {
        require(!profile.pinEnabled)
        val index = if (profile.usesPrimaryAddons) 1 else profile.index
        return authenticated { signedIn ->
            val addons = mutableListOf<NuvioAddon>()
            val pageSize = 100
            var offset = 0
            do {
                val path = "/rest/v1/addons?select=id,url,name&enabled=eq.true" +
                    "&user_id=eq.${signedIn.user}&profile_id=eq.$index" +
                    "&order=sort_order.asc,id.asc&limit=$pageSize&offset=$offset"
                val page = JSONArray(apiRequest(path, signedIn.access))
                addons += page.objects().map { item ->
                    NuvioAddon(item.getString("id"), item.nonEmpty("name") ?: "Addon", item.getString("url"))
                }
                offset += page.length()
            } while (page.length() == pageSize)
            addons
        }
    }

    suspend fun signOut(): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            val token = session?.access
            store.clear()
            session = null
            if (token == null) return@withLock true
            try {
                apiRequest("/auth/v1/logout?scope=local", token, JSONObject())
                true
            } catch (error: ResponseError) {
                error.status == 401 || error.status == 403
            } catch (_: IOException) {
                false
            }
        }
    }

    private suspend fun <T> authenticated(request: (NuvioSession) -> T): T =
        withContext(Dispatchers.IO) {
            lock.withLock {
                var current = session ?: throw SignInRequired()
                val refreshed = current.expiresAt <= System.currentTimeMillis() + 30_000
                if (refreshed) current = refresh(current)
                try {
                    request(current)
                } catch (error: ResponseError) {
                    if (error.status != 401) throw error
                    if (refreshed) expire()
                    val renewed = refresh(current)
                    try {
                        request(renewed)
                    } catch (retryError: ResponseError) {
                        if (retryError.status == 401) expire()
                        throw retryError
                    }
                }
            }
        }

    private fun refresh(current: NuvioSession): NuvioSession {
        val refreshed = try {
            tokenRequest("refresh_token", JSONObject().put("refresh_token", current.refresh), current.user)
        } catch (error: ResponseError) {
            if (error.status in listOf(400, 401, 403)) expire()
            throw error
        }
        check(refreshed.user == current.user)
        store.save(refreshed)
        session = refreshed
        return refreshed
    }

    private fun expire(): Nothing {
        store.clear()
        session = null
        throw SignInRequired()
    }

    private fun tokenRequest(grant: String, payload: JSONObject, fallbackUser: String?): NuvioSession {
        val response = JSONObject(apiRequest("/auth/v1/token?grant_type=$grant", body = payload))
        val user = response.optJSONObject("user")?.nonEmpty("id") ?: requireNotNull(fallbackUser)
        return NuvioSession(
            user = UUID.fromString(user).toString(),
            access = response.getString("access_token"),
            refresh = response.getString("refresh_token"),
            expiresAt = System.currentTimeMillis() + response.getLong("expires_in") * 1_000,
        )
    }
}

internal fun parseProfiles(response: JSONArray): List<NuvioProfile> =
    response.objects().map { item ->
        NuvioProfile(
            index = item.getInt("profile_index"),
            name = item.getString("name"),
            usesPrimaryAddons = item.getBoolean("uses_primary_addons"),
            pinEnabled = item.getBoolean("pin_enabled"),
        )
    }.sortedBy(NuvioProfile::index)

private data class NuvioSession(val user: String, val access: String, val refresh: String, val expiresAt: Long)

private class SessionStore(context: Context) {
    private val preferences = context.getSharedPreferences("nuvio_account", Context.MODE_PRIVATE)

    fun save(session: NuvioSession) {
        val payload = JSONObject()
            .put("user", session.user)
            .put("access", session.access)
            .put("refresh", session.refresh)
            .put("expires", session.expiresAt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getKey())
        val ciphertext = cipher.doFinal(payload.toString().toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(cipher.iv + ciphertext, Base64.NO_WRAP)
        if (!preferences.edit().putString("session", encoded).commit()) throw IOException()
    }

    fun load(): NuvioSession? {
        val encoded = preferences.getString("session", null) ?: return null
        try {
            val bytes = Base64.decode(encoded, Base64.NO_WRAP)
            require(bytes.size > 12)
            val key = keyStore().getKey(KeyAlias, null) as? SecretKey ?: throw GeneralSecurityException()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes.copyOf(12)))
            val data = JSONObject(cipher.doFinal(bytes, 12, bytes.size - 12).toString(Charsets.UTF_8))
            return NuvioSession(
                user = UUID.fromString(data.getString("user")).toString(),
                access = data.getString("access"),
                refresh = data.getString("refresh"),
                expiresAt = data.getLong("expires"),
            )
        } catch (_: Exception) {
            clear()
            return null
        }
    }

    fun clear() {
        if (!preferences.edit().remove("session").commit()) throw IOException()
    }

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun getKey(): SecretKey {
        val existing = keyStore().getKey(KeyAlias, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(KeyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }
}

private fun apiRequest(
    path: String,
    token: String? = null,
    body: JSONObject? = null,
    method: String = if (body == null) "GET" else "POST",
): String {
    val headers = buildMap {
        put("apikey", PublishableKey)
        if (token != null) put("Authorization", "Bearer $token")
    }
    return fetchJson(URI.create(Api + path), headers, body, method)
}

internal fun fetchJson(
    url: URI,
    headers: Map<String, String> = emptyMap(),
    body: JSONObject? = null,
    method: String = if (body == null) "GET" else "POST",
): String {
    val connection = url.toURL().openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 5_000
        connection.readTimeout = 7_000
        connection.requestMethod = method
        connection.setRequestProperty("Accept", "application/json")
        headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        }
        val status = connection.responseCode
        if (status !in 200..299) throw ResponseError(status)
        if (status == 204) return ""
        return connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val json = StringBuilder()
            val buffer = CharArray(8_192)
            while (true) {
                val count = reader.read(buffer)
                if (count == -1) break
                if (json.length + count > 2_000_000) throw IOException()
                json.append(buffer, 0, count)
            }
            json.toString()
        }
    } finally {
        connection.disconnect()
    }
}

internal fun JSONArray.objects(): List<JSONObject> =
    (0 until length()).mapNotNull(::optJSONObject)

internal fun JSONObject.nonEmpty(key: String): String? =
    (opt(key) as? String)?.takeIf(String::isNotBlank)
