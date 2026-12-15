package com.twaldow.koe.data.remote

import android.content.Context
import android.util.Log
import com.twaldow.koe.BuildConfig
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Spike LAN-Fallback, nur Debug: waehlt zwischen Tailscale- und LAN-Basis-URL. Im Release-Build
 * wird [HostInterceptor] nicht eingebaut, hier laeuft nichts.
 */
object ServerSelector {
    private const val TAG = "KoeNet"
    private const val PREFS = "lab_settings"
    private const val KEY_FORCE_LAN = "force_lan"

    enum class Server(val label: String) { TAILSCALE("Tailscale"), LAN("Heimnetz") }

    private val _active = MutableStateFlow<Server?>(null)
    val active: StateFlow<Server?> = _active

    @Volatile private var forceLan = false
    private val lock = Any()

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS)
        .callTimeout(2, TimeUnit.SECONDS)
        .build()

    fun init(context: Context) {
        forceLan = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_FORCE_LAN, false)
    }

    fun isForceLan(): Boolean = forceLan

    fun setForceLan(context: Context, force: Boolean) {
        forceLan = force
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_FORCE_LAN, force).apply()
        _active.value = null // naechster Request waehlt neu
    }

    private fun urlOf(server: Server): HttpUrl? =
        when (server) {
            Server.TAILSCALE -> BuildConfig.BASE_URL_TAILSCALE
            Server.LAN -> BuildConfig.BASE_URL_LAN
        }.takeIf { it.isNotBlank() }?.toHttpUrlOrNull()

    private fun isReachable(url: HttpUrl): Boolean = try {
        val req = Request.Builder()
            .url(url.newBuilder().addPathSegment("health").build())
            .header("Authorization", "Bearer ${BuildConfig.API_TOKEN}")
            .build()
        // Jede Antwort ausser 5xx heisst: Server ist da (auch 401 bei falschem Token).
        probeClient.newCall(req).execute().use { it.code < 500 }
    } catch (e: Exception) {
        Log.d(TAG, "health fehlgeschlagen: ${e.javaClass.simpleName}")
        false
    }

    /** Blockierend (Netzwerk) - nur von OkHttp-Threads aufrufen. */
    fun probe(): Server {
        val order = if (forceLan) listOf(Server.LAN) else listOf(Server.TAILSCALE, Server.LAN)
        for (s in order) {
            val url = urlOf(s) ?: continue
            if (isReachable(url)) {
                _active.value = s
                Log.i(TAG, "Aktive URL: ${s.label} ($url)")
                return s
            }
        }
        val fallback = if (forceLan) Server.LAN else Server.TAILSCALE
        _active.value = fallback
        Log.w(TAG, "Keine URL erreichbar, bleibe bei ${fallback.label}")
        return fallback
    }

    internal fun current(): Server = _active.value ?: synchronized(lock) { _active.value ?: probe() }

    internal fun urlFor(server: Server): HttpUrl? = urlOf(server)

    internal fun invalidate() { _active.value = null }
}

/** Schreibt Scheme/Host/Port des Requests auf die aktive URL um; bei IOException neu proben, 1 Retry. */
internal class HostInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val first = rewrite(original, ServerSelector.current())
        return try {
            chain.proceed(first)
        } catch (e: java.io.IOException) {
            Log.w("KoeNet", "Netzwerkfehler, pruefe URLs neu: ${e.javaClass.simpleName}")
            ServerSelector.invalidate()
            chain.proceed(rewrite(original, ServerSelector.current()))
        }
    }

    private fun rewrite(request: Request, server: ServerSelector.Server): Request {
        val target = ServerSelector.urlFor(server) ?: return request
        val url = request.url.newBuilder()
            .scheme(target.scheme).host(target.host).port(target.port)
            .build()
        return request.newBuilder().url(url).build()
    }
}
