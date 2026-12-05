package com.example.qwix.model

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Accès Firestore (même principe que FocusParty) :
 *  - lectures temps réel = snapshot listeners exposés en Flow (callbackFlow)
 *  - écritures de jeu = transactions qui appliquent une règle pure de [QwixRules]
 */
class Database(
    private val store: FirebaseFirestore = Firebase.firestore
) {
    companion object {
        private const val TAG = "QwixDatabase"
        private val _db by lazy { Database() }
        fun getInstance(): Database = _db
    }

    private val users = store.collection("Users")
    private val games = store.collection("games")

    // ---------- Utilisateurs ----------

    suspend fun addUser(uid: String, email: String, pseudo: String) {
        users.document(uid).set(
            mapOf(
                "uid" to uid,
                "email" to email,
                "pseudo" to pseudo
            )
        ).await()
    }

    suspend fun getPseudo(uid: String): String {
        val snap = try {
            users.document(uid).get().await()
        } catch (e: Exception) {
            Log.e(TAG, "getPseudo", e)
            null
        }
        return snap?.getString("pseudo")?.takeIf { it.isNotBlank() }
            ?: snap?.getString("email")?.substringBefore("@")
            ?: "Joueur"
    }

    // ---------- Parties ----------

    /** Crée une partie dont [hostId] est le premier joueur, retourne son id. */
    suspend fun createGame(name: String, mode: GameMode, allowDuplicates: Boolean, timed: Boolean, highlights: Boolean, hostId: String, hostName: String): String {
        val doc = games.document()
        val game = Game(
            id = doc.id,
            name = name,
            hostId = hostId,
            status = GameStatus.WAITING,
            mode = mode,
            timed = timed,
            highlights = highlights,
            layout = QwixRules.generateLayout(mode, allowDuplicates),
            players = listOf(hostId),
            playerNames = mapOf(hostId to hostName),
            createdAt = System.currentTimeMillis(),
            sheets = mapOf(hostId to ScoreSheet())
        )
        doc.set(game.toMap()).await()
        return doc.id
    }

    /** Parties en attente de joueurs (vue "choisir une partie"). */
    fun getOpenGames(): Flow<List<Game>> = callbackFlow {
        val reg = games
            .whereEqualTo("status", GameStatus.WAITING.name)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.e(TAG, "getOpenGames", err)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                trySend(snap?.documents?.mapNotNull { it.toGame() }.orEmpty())
            }
        awaitClose { reg.remove() }
    }

    /** Parties dont [uid] fait partie (tous statuts). */
    fun getGamesOf(uid: String): Flow<List<Game>> = callbackFlow {
        val reg = games
            .whereArrayContains("players", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.e(TAG, "getGamesOf", err)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                trySend(snap?.documents?.mapNotNull { it.toGame() }.orEmpty())
            }
        awaitClose { reg.remove() }
    }

    /** Partie en temps réel ; émet null si elle n'existe pas / plus. */
    fun getGameById(gameId: String): Flow<Game?> = callbackFlow {
        val reg = games.document(gameId).addSnapshotListener { snap, err ->
            if (err != null) {
                Log.e(TAG, "getGameById", err)
                trySend(null)
                return@addSnapshotListener
            }
            trySend(snap?.toGame())
        }
        awaitClose { reg.remove() }
    }

    /**
     * Applique [transform] à la partie dans une transaction Firestore.
     * Si [transform] renvoie null, la partie est supprimée.
     * Les [GameRuleException] levées par la règle remontent à l'appelant.
     */
    suspend fun updateGame(gameId: String, transform: (Game) -> Game?) {
        val ref = games.document(gameId)
        store.runTransaction { tx ->
            val game = tx.get(ref).toGame() ?: throw GameRuleException("Cette partie n'existe plus.")
            val updated = transform(game)
            when {
                updated == null -> tx.delete(ref)
                updated != game -> tx.set(ref, updated.toMap())
                else -> {} // rien n'a changé (ex. chrono pas encore expiré) : pas d'écriture
            }
            true
        }.await()
    }

    private fun DocumentSnapshot.toGame(): Game? = data?.let { gameFromMap(id, it) }
}
