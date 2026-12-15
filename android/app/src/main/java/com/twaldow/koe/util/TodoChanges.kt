package com.twaldow.koe.util

import android.content.Context
import com.twaldow.koe.widget.WidgetRefresh
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * App-weites Signal "Todos geändert". Jede Stelle, die Todos AUSSERHALB der App-ViewModels ändert
 * (Aufnahme-Screen, Abhaken im Widget, "Erledigt" in der Benachrichtigung), ruft [changedOutsideApp];
 * Main- und Fokus-ViewModel laden daraufhin still neu. Zieht zugleich die Widgets nach.
 * Die ViewModels selbst rufen [WidgetRefresh] direkt (kein Signal, sonst Schleife).
 */
object TodoChanges {
    private val _events = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<Unit> = _events.asSharedFlow()

    fun changedOutsideApp(context: Context) {
        _events.tryEmit(Unit)
        WidgetRefresh.all(context)
    }
}
