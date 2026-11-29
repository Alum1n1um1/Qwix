package com.example.qwix.utils

import android.content.Context
import androidx.core.content.edit
import com.example.qwix.model.GameRuleException
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

/** Utilisateur Firebase connecté (évalué à chaque appel, pas de uid figé). */
object Session {
    val uid: String get() = Firebase.auth.currentUser?.uid ?: ""
    val isLoggedIn: Boolean get() = Firebase.auth.currentUser != null

    private const val PREFS = "qwix_session"
    private const val KEY_EMAIL = "last_email"

    /** Dernier email utilisé pour se connecter (pré-rempli sur l'écran de connexion). */
    fun lastEmail(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EMAIL, "") ?: ""

    fun saveEmail(context: Context, email: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY_EMAIL, email.trim()) }
    }
}

/** Message lisible : les erreurs de règle peuvent être enveloppées par la transaction Firestore. */
fun Throwable.userMessage(): String {
    var t: Throwable? = this
    while (t != null) {
        if (t is GameRuleException) return t.message ?: "Action impossible."
        t = t.cause
    }
    return localizedMessage ?: "Erreur inconnue."
}
