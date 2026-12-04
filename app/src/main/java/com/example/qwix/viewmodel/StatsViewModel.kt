package com.example.qwix.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.qwix.model.Database
import com.example.qwix.model.PlayerStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Stats d'un joueur ([uid]), recalculées en temps réel à partir de ses parties terminées. */
class StatsViewModel(
    db: Database,
    val uid: String
) : ViewModel() {

    /** null tant que les parties n'ont pas été chargées. */
    val stats: StateFlow<PlayerStats?> =
        db.getGamesOf(uid)
            .map { PlayerStats.compute(uid, it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _pseudo = MutableStateFlow("")
    val pseudo: StateFlow<String> = _pseudo.asStateFlow()

    init {
        viewModelScope.launch { _pseudo.value = db.getPseudo(uid) }
    }
}
