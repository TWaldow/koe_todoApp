package com.twaldow.koe.util

import android.util.Log
import com.twaldow.koe.data.remote.NotSignedInException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import retrofit2.HttpException

/**
 * Bildet Exceptions/HTTP-Status auf feste, nutzerverständliche Texte ab - einzige Stelle
 * dafür, genutzt von allen Screens (siehe spec-v1.md Abschnitt 3 "Fehlerfall"). In der UI
 * landen nie Hostname, URL, IP oder rohe Exception-Texte; Details (inklusive Hostname aus
 * [throwable]) nur über [Log.e] in Logcat. Transkripte, Todo-Texte und Tokens werden an
 * keiner Aufruferstelle hier übergeben, also auch nicht mitgeloggt.
 */
fun describeError(tag: String, throwable: Throwable): String {
    Log.e(tag, "Request fehlgeschlagen", throwable)
    return when (throwable) {
        is NotSignedInException -> "In Koe anmelden"
        is UnknownHostException, is ConnectException, is NoRouteToHostException ->
            "Server nicht erreichbar. Ist Tailscale aktiv?"
        is SocketTimeoutException ->
            "Server antwortet nicht. Später erneut versuchen."
        is HttpException -> when (throwable.code()) {
            401 -> "In Koe anmelden"
            403 -> "Anmeldung am Server fehlgeschlagen."
            in 500..599 -> "Serverfehler. Details in den Logs."
            else -> "Unbekannter Fehler."
        }
        else -> "Unbekannter Fehler."
    }
}
