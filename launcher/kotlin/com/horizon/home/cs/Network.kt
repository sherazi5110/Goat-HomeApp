package com.horizon.home.cs

import android.util.Log
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.insecureApp
import com.lagradost.nicehttp.ignoreAllSSLErrors
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Configures the shared clients extensions use (`app`, `insecureApp`), like upstream's Requests.initClient
 * (from Stream Goat): an HTTP cache, bounded timeouts, a persistent cookie store, IPv4 first and one retry on
 * connection resets.
 */
object Network {
    lateinit var client: OkHttpClient
        private set
    val cookies by lazy { PersistentCookieJar(File(App.context.filesDir, "network/cookies.json")) }

    fun init() {
        val cache = Cache(File(App.context.cacheDir, "http_cache"), 60L * 1024 * 1024)
        val dispatcher = Dispatcher().apply {
            maxRequests = 96
            maxRequestsPerHost = 16
        }
        client = OkHttpClient.Builder()
            .cache(cache)
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(24, 90, TimeUnit.SECONDS))
            .cookieJar(cookies)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .dns(Ipv4First)
            .addInterceptor(RetryOnReset)
            .build()
        app.baseClient = client
        insecureApp.baseClient = client.newBuilder().ignoreAllSSLErrors().build()
    }

    /** IPv4 first: try IPv6 only after every IPv4 address (broken IPv6 at home made requests hang). */
    private object Ipv4First : Dns {
        override fun lookup(hostname: String): List<InetAddress> =
            Dns.SYSTEM.lookup(hostname).sortedBy { if (it is Inet4Address) 0 else 1 }
    }

    private object RetryOnReset : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            return try {
                chain.proceed(request)
            } catch (e: IOException) {
                val reset = e.message?.contains("reset", ignoreCase = true) == true ||
                    e is java.io.EOFException || e.javaClass.simpleName == "StreamResetException"
                if (!reset || request.method != "GET" || chain.call().isCanceled()) throw e
                chain.proceed(request)
            }
        }
    }
}

/** Cookie store persisted to disk; session cookies live until the app exits. */
class PersistentCookieJar(private val file: File) : CookieJar {
    private val store = ConcurrentHashMap<String, Cookie>()
    private val persistent = ConcurrentHashMap<String, Boolean>()

    init {
        runCatching {
            if (!file.exists()) return@runCatching
            val array = JSONArray(file.readText())
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val cookie = Cookie.Builder().name(o.getString("name")).value(o.getString("value"))
                    .apply { if (o.optBoolean("hostOnly")) hostOnlyDomain(o.getString("domain")) else domain(o.getString("domain")) }
                    .path(o.getString("path")).expiresAt(o.getLong("expiresAt"))
                    .apply { if (o.optBoolean("secure")) secure(); if (o.optBoolean("httpOnly")) httpOnly() }
                    .build()
                if (cookie.expiresAt > System.currentTimeMillis()) put(cookie, persist = true)
            }
        }.onFailure { Log.w("cookies", "couldn't read cookie store: $it") }
    }

    private fun key(c: Cookie) = "${c.domain}|${c.path}|${c.name}"

    private fun put(cookie: Cookie, persist: Boolean) {
        store[key(cookie)] = cookie
        persistent[key(cookie)] = persist
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { put(it, it.persistent) }
        if (cookies.any { it.persistent }) save()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        store.entries.removeIf { it.value.expiresAt < now }
        return store.values.filter { it.matches(url) }
    }

    fun clear() {
        store.clear()
        persistent.clear()
        file.delete()
    }

    @Synchronized
    private fun save() {
        val array = JSONArray()
        store.forEach { (k, c) ->
            if (persistent[k] != true) return@forEach
            array.put(JSONObject().put("name", c.name).put("value", c.value).put("domain", c.domain).put("path", c.path)
                .put("expiresAt", c.expiresAt).put("secure", c.secure).put("httpOnly", c.httpOnly).put("hostOnly", c.hostOnly))
        }
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(array.toString())
        tmp.renameTo(file)
    }
}
