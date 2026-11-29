package com.example.qwix.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.qwix.model.Database
import com.example.qwix.model.Game
import com.example.qwix.model.QwixColor
import com.example.qwix.model.QwixRules
import com.example.qwix.utils.Session
import com.example.qwix.utils.userMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Comme le chrono de FocusParty : l'état vit dans Firestore, chaque client l'écoute
 * en temps réel ; les actions écrivent dans Firestore (en transaction) et l'UI se met
 * à jour via le listener, pour tous les joueurs en même temps.
 */
class GameViewModel(
    private val db: Database,
    private val gameId: String
) : ViewModel() {

    val myUid: String = Session.uid

    val game: StateFlow<Game?> =
        db.getGameById(gameId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Heure locale, rafraîchie régulièrement : sert au compte à rebours et à faire expirer les choix. */
    private val _now = MutableStateFlow(System.currentTimeMillis())
    val now: StateFlow<Long> = _now.asStateFlow()

    private var lastTimeoutAttempt = 0L

    init {
        viewModelScope.launch {
            while (isActive) {
                val t = System.currentTimeMillis()
                _now.value = t
                game.value?.let { checkTimeouts(it, t) }
                delay(250)
            }
        }
    }

    /**
     * Chaque client fait expirer son propre choix à l'échéance, et celui des autres joueurs
     * avec un léger délai de grâce (joueur déconnecté, horloges légèrement décalées).
     * La règle est rejouée dans une transaction : plusieurs clients peuvent la déclencher sans risque.
     */
    private fun checkTimeouts(game: Game, t: Long) {
        val mine = QwixRules.myDeadline(game, myUid)
        val any = QwixRules.nextDeadline(game) ?: return
        val myTurnDue = mine != null && t >= mine
        if (!myTurnDue && t < any + QwixRules.TIMEOUT_GRACE_MS) return
        if (t - lastTimeoutAttempt < 2_000) return
        lastTimeoutAttempt = t
        val offset = if (myTurnDue) 0L else QwixRules.TIMEOUT_GRACE_MS
        viewModelScope.launch {
            try {
                db.updateGame(gameId) { QwixRules.applyTimeouts(it, System.currentTimeMillis() - offset) }
            } catch (_: Exception) {
                // Silencieux : un autre client a pu faire expirer le choix en même temps, on réessaiera.
            }
        }
    }

    fun clearError() {
        _error.value = null
    }

    private fun act(rule: (Game) -> Game?) {
        viewModelScope.launch {
            try {
                db.updateGame(gameId, rule)
            } catch (e: Exception) {
                _error.value = e.userMessage()
            }
        }
    }

    fun startGame() = act { QwixRules.start(it, myUid) }

    fun roll() = act { QwixRules.roll(it, myUid) }

    fun cross(color: QwixColor, value: Int) = act { QwixRules.cross(it, myUid, color, value) }

    fun pass() = act { QwixRules.pass(it, myUid) }

    /** [onLeft] navigue : la navigation reste dans le composable (NavController jamais périmé). */
    fun leave(onLeft: () -> Unit) {
        viewModelScope.launch {
            try {
                db.updateGame(gameId) { QwixRules.leave(it, myUid) }
                onLeft()
            } catch (e: Exception) {
                _error.value = e.userMessage()
            }
        }
    }
}
