package com.example.qwix.viewmodel.factories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.qwix.model.Database
import com.example.qwix.viewmodel.GameListViewModel
import com.example.qwix.viewmodel.GameViewModel
import com.example.qwix.viewmodel.LoginViewModel
import com.example.qwix.viewmodel.RegisterViewModel
import com.example.qwix.viewmodel.StatsViewModel

// Une factory par ViewModel, comme dans FocusParty.

class LoginViewModelFactory : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LoginViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return LoginViewModel() as T
        }
        error("Unknown VM: $modelClass")
    }
}

class RegisterViewModelFactory(
    private val db: Database
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(RegisterViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return RegisterViewModel(db) as T
        }
        error("Unknown VM: $modelClass")
    }
}

class GameListViewModelFactory(
    private val db: Database
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(GameListViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return GameListViewModel(db) as T
        }
        error("Unknown VM: $modelClass")
    }
}

class GameViewModelFactory(
    private val db: Database,
    private val gameId: String
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(GameViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return GameViewModel(db, gameId) as T
        }
        error("Unknown VM: $modelClass")
    }
}

class StatsViewModelFactory(
    private val db: Database,
    private val uid: String
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(StatsViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return StatsViewModel(db, uid) as T
        }
        error("Unknown VM: $modelClass")
    }
}
