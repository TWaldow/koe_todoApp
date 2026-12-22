package com.twaldow.koe.data.remote

import java.io.IOException

/** Kein Profil-Code gespeichert: der Request wird gar nicht erst gesendet (siehe NetworkModule). */
class NotSignedInException : IOException("Kein Profil-Code gespeichert")
