package me.ecogaming.heartratemonitor.database

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Changes whenever measurements are saved or cleared. A measurement may be saved after the next
 * screen was already created, so screens have to collect this instead of loading only once.
 */
object HistoryChanges {
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    internal fun notifyChanged() = _version.update { it + 1 }
}
