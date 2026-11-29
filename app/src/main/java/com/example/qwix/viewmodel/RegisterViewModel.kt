package com.example.qwix.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.qwix.model.Database
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class RegisterViewModel(
    private val db: Database,
    private val auth: FirebaseAuth = Firebase.auth
) : ViewModel() {

    private val _registerSuccess = MutableStateFlow(false)
    val registerSuccess: StateFlow<Boolean> = _registerSuccess.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun register(pseudo: String, email: String, password: String) {
        if (pseudo.isBlank() || email.isBlank() || password.length < 6) {
            _error.value = "Pseudo et email requis, mot de passe de 6 caractères minimum."
            return
        }
        _error.value = null
        viewModelScope.launch {
            try {
                val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
                val uid = result.user?.uid ?: error("Utilisateur non créé")
                db.addUser(uid, email.trim(), pseudo.trim())
                _registerSuccess.value = true
            } catch (e: Exception) {
                _error.value = e.localizedMessage ?: "Inscription impossible."
            }
        }
    }
}
