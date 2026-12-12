package com.exteragram.messenger.badges

import com.exteragram.messenger.utils.StealthMode
import com.exteragram.messenger.utils.network.ExteraHttpClient
import kotlinx.coroutines.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.telegram.messenger.UserConfig
import java.util.concurrent.TimeUnit

/** Main thread only, except for the bounded download. UserConfig clears these keys on logout. */
class LocalBadgeRegistry private constructor(private val account: Int, val owner: Long, private val login: Int) {
    private val user get() = UserConfig.getInstance(account)
    private val prefs get() = user.preferences
    private val key = "wgLabels.$owner."
    private var generation = 0
    private var cache: LocalBadgeFile? = null
    var syncing = false
        private set
    var changed: (() -> Unit)? = null
    val url get() = prefs.getString(key + "url", "").orEmpty()
    val automatic get() = prefs.getBoolean(key + "auto", false)
    val lastAttempt get() = prefs.getLong(key + "time", 0L)
    val success get() = prefs.getBoolean(key + "ok", false)

    fun valid() = owner > 0 && user.clientUserId == owner && user.loginTime == login && StealthMode.isUnlocked()

    fun data(): LocalBadgeFile {
        if (!valid()) return LocalBadgeFile(0)
        return cache ?: runCatching {
            LocalBadgeFile.parse(prefs.getString(key + "data", null)!!, owner)
        }.getOrElse { LocalBadgeFile(owner) }.also { cache = it }
    }

    fun setUrl(value: String): Boolean {
        if (!valid()) return false
        if (value.isNotEmpty()) {
            val parsed = value.toHttpUrlOrNull() ?: return false
            if (!parsed.isHttps || parsed.username.isNotEmpty() || parsed.password.isNotEmpty() ||
                parsed.fragment != null || value.length > 2048) return false
        }
        if (value != url) {
            generation++
            prefs.edit().putString(key + "url", value).remove(key + "auto")
                .remove(key + "time").remove(key + "ok").apply()
        }
        return true
    }

    fun setAutomatic(enabled: Boolean) {
        if (!valid() || url.isBlank()) return
        generation++
        prefs.edit().putBoolean(key + "auto", enabled).apply()
    }

    fun reset() {
        if (!valid()) return
        generation++
        cache = null
        prefs.edit().remove(key + "url").remove(key + "auto").remove(key + "data")
            .remove(key + "time").remove(key + "ok").apply()
    }

    // A local change pauses automatic replacement. Never persist source URLs in public files.
    fun replace(input: LocalBadgeFile) {
        check(valid())
        val encoded = input.encode()
        val verified = LocalBadgeFile.parse(encoded, owner)
        cache = verified
        generation++
        prefs.edit().putString(key + "data", encoded).remove(key + "auto").apply()
    }

    fun sync(manual: Boolean = false) {
        if (!valid() || syncing || url.isEmpty()) return
        val now = System.currentTimeMillis()
        if (!manual && (!automatic || now - lastAttempt in 0L until TimeUnit.HOURS.toMillis(6))) return
        val source = url
        val token = ++generation
        syncing = true
        changed?.invoke()
        scope.launch {
            val list = runCatching {
                withContext(Dispatchers.IO) {
                    val request = Request.Builder().url(source).header("Accept", "application/json").build()
                    client.newCall(request).execute().use { response ->
                        require(response.isSuccessful)
                        val json = LocalBadgeFile.read(requireNotNull(response.body).byteStream())
                        val parsed = LocalBadgeFile.parse(json, owner)
                        require(parsed.encode().toByteArray().size <= LocalBadgeFile.MAX_BYTES)
                        parsed
                    }
                }
            }.getOrNull()
            syncing = false
            if (!valid()) return@launch
            if (token == generation && source == url) {
                val editor = prefs.edit().putLong(key + "time", System.currentTimeMillis()).putBoolean(key + "ok", list != null)
                if (list != null) {
                    editor.putString(key + "data", list.encode())
                    cache = list
                }
                editor.apply()
            }
            changed?.invoke()
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        private val client by lazy {
            ExteraHttpClient.client.newBuilder().followRedirects(false).followSslRedirects(false)
                .callTimeout(20, TimeUnit.SECONDS).build()
        }
        private val instances = mutableMapOf<Int, LocalBadgeRegistry>()
        @JvmStatic fun get(account: Int): LocalBadgeRegistry {
            val user = UserConfig.getInstance(account)
            val old = instances[account]
            if (old != null && old.owner == user.clientUserId && old.login == user.loginTime) return old
            return LocalBadgeRegistry(account, user.clientUserId, user.loginTime).also { instances[account] = it }
        }

        @JvmStatic fun onProfile(account: Int) {
            if (StealthMode.isUnlocked()) get(account).sync()
        }
    }
}
