package com.example.qwix.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.qwix.model.Database
import com.example.qwix.model.Game
import com.example.qwix.model.GameMode
import com.example.qwix.model.GameStatus
import com.example.qwix.model.QwixRules
import com.example.qwix.utils.Session
import com.example.qwix.utils.userMessage
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * La navigation reste dans les composables (callbacks) : un ViewModel survit à la recréation
 * de l'activité, il ne doit donc pas garder de référence vers un NavController qui serait périmé.
 */
class GameListViewModel(
    private val db: Database
) : ViewModel() {

    val myUid: String = Session.uid

    /** Parties auxquelles je participe et qui ne sont pas terminées. */
    val myGames: StateFlow<List<Game>> =
        db.getGamesOf(myUid)
            .map { list -> list.filter { it.status != GameStatus.FINISHED }.sortedByDescending { it.createdAt } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Parties en attente que je peux rejoindre. */
    val openGames: StateFlow<List<Game>> =
        db.getOpenGames()
            .map { list -> list.filter { myUid !in it.players }.sortedByDescending { it.createdAt } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Mon pseudo, pour proposer le nom de salon par défaut. */
    private val _pseudo = MutableStateFlow("")
    val pseudo: StateFlow<String> = _pseudo.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        viewModelScope.launch { _pseudo.value = db.getPseudo(myUid) }
    }

    fun defaultGameName(pseudo: String = _pseudo.value): String =
        "Salon de ${pseudo.ifBlank { "…" }}"

    fun clearError() {
        _error.value = null
    }

    fun createGame(
        name: String,
        mode: GameMode,
        allowDuplicates: Boolean,
        timed: Boolean,
        highlights: Boolean,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val pseudo = _pseudo.value.ifBlank { db.getPseudo(myUid) }
                val id = db.createGame(
                    name = name.trim().ifBlank { defaultGameName(pseudo) },
                    mode = mode,
                    allowDuplicates = allowDuplicates,
                    timed = timed,
                    highlights = highlights,
                    hostId = myUid,
                    hostName = pseudo
                )
                onCreated(id)
            } catch (e: Exception) {
                _error.value = e.userMessage()
            }
        }
    }

    fun joinGame(game: Game, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val pseudo = _pseudo.value.ifBlank { db.getPseudo(myUid) }
                db.updateGame(game.id) { QwixRules.join(it, myUid, pseudo) }
                onJoined(game.id)
            } catch (e: Exception) {
                _error.value = e.userMessage()
            }
        }
    }

    fun logout() {
        Firebase.auth.signOut()
    }
}
