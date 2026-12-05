package com.example.qwix.view

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.focus.onFocusChanged
import com.example.qwix.model.GameMode
import com.example.qwix.utils.rememberIsOnline
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.qwix.model.Game
import com.example.qwix.model.GameStatus
import com.example.qwix.model.PlayerStep
import com.example.qwix.model.QwixRules
import com.example.qwix.viewmodel.GameListViewModel

/** Vue de choix des parties : mes parties en cours + parties disponibles à rejoindre. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameListScreen(
    vm: GameListViewModel,
    onOpenGame: (String) -> Unit,
    onOpenStats: () -> Unit,
    onLoggedOut: () -> Unit
) {
    val myGames by vm.myGames.collectAsStateWithLifecycle()
    val openGames by vm.openGames.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val pseudo by vm.pseudo.collectAsStateWithLifecycle()
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    val online = rememberIsOnline()

    LaunchedEffect(error) {
        error?.let {
            snackbar.showSnackbar(it)
            vm.clearError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Qwix — Parties", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!online) OfflineLabel()
                    }
                },
                actions = {
                    TextButton(onClick = onOpenStats) { Text("Mes stats") }
                    IconButton(onClick = { confirmLogout = true }) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Déconnexion")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreate = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Créer une partie") }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (myGames.isNotEmpty()) {
                item { SectionTitle("Mes parties en cours") }
                items(myGames, key = { "mine-${it.id}" }) { game ->
                    MyGameCard(game, vm.myUid, onOpen = { onOpenGame(game.id) })
                }
            }

            item { SectionTitle("Parties disponibles") }
            if (openGames.isEmpty()) {
                item {
                    Text(
                        "Aucune partie disponible pour le moment. Crée la tienne !",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(openGames, key = { "open-${it.id}" }) { game ->
                    OpenGameCard(game, onJoin = { vm.joinGame(game, onOpenGame) })
                }
            }
            item { Spacer(Modifier.height(80.dp)) } // place pour le FAB
        }
    }

    if (showCreate) {
        CreateGameDialog(
            defaultName = vm.defaultGameName(pseudo),
            onDismiss = { showCreate = false },
            onCreate = { name, mode, allowDuplicates, timed, highlights ->
                showCreate = false
                vm.createGame(name, mode, allowDuplicates, timed, highlights, onOpenGame)
            }
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Se déconnecter ?") },
            text = { Text("Tu devras te reconnecter au prochain lancement de l'app.") },
            confirmButton = {
                Button(onClick = {
                    confirmLogout = false
                    vm.logout()
                    onLoggedOut()
                }) { Text("Déconnexion") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("Annuler") }
            }
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
    )
}

@Composable
private fun MyGameCard(game: Game, myUid: String, onOpen: () -> Unit) {
    val step = QwixRules.stepOf(game, myUid)
    val myAction = step == PlayerStep.ROLL || step == PlayerStep.WHITE || step == PlayerStep.COLOR
    val subtitle = when (game.status) {
        GameStatus.WAITING -> "En attente de joueurs (${game.players.size})"
        GameStatus.PLAYING ->
            if (myAction) "À toi de jouer !"
            else "En cours — tour de ${game.currentPlayerId?.let(game::nameOf) ?: "?"}"
        GameStatus.FINISHED -> "Terminée"
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
        colors = CardDefaults.cardColors(
            containerColor = if (myAction) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(game.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun OpenGameCard(game: Game, onJoin: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(game.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Hôte : ${game.nameOf(game.hostId)} · Mode : ${game.mode.label}" +
                        (if (game.timed) " · chrono" else "") + if (game.highlights) "" else " · sans surbrillance",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                    Text("${game.players.size}")
                }
            }
            Button(onClick = onJoin) {
                Text("Rejoindre")
            }
        }
    }
}

@Composable
private fun CreateGameDialog(
    defaultName: String,
    onDismiss: () -> Unit,
    onCreate: (name: String, mode: GameMode, allowDuplicates: Boolean, timed: Boolean, highlights: Boolean) -> Unit
) {
    // null = nom par défaut affiché ; il s'efface dès que le créateur touche le champ.
    var name by rememberSaveable { mutableStateOf<String?>(null) }
    var mode by rememberSaveable { mutableStateOf(GameMode.NORMAL) }
    var allowDuplicates by rememberSaveable { mutableStateOf(true) }
    var timed by rememberSaveable { mutableStateOf(false) }
    var highlights by rememberSaveable { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nouvelle partie") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name ?: defaultName,
                    onValueChange = { name = it.take(30) },
                    label = { Text("Nom du salon") },
                    placeholder = { Text(defaultName) },
                    singleLine = true,
                    modifier = Modifier.onFocusChanged { if (it.isFocused && name == null) name = "" }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = timed, onValueChange = { timed = it }, role = Role.Switch),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Avec chrono", fontWeight = FontWeight.Bold)
                        Text(
                            "10 s pour lancer les dés, 30 s par phase. Temps écoulé = le joueur ne joue pas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = timed, onCheckedChange = null)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = highlights, onValueChange = { highlights = it }, role = Role.Switch),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Surbrillance des cases", fontWeight = FontWeight.Bold)
                        Text(
                            if (highlights) "Les cases jouables sont mises en évidence."
                            else "Aucune aide : à chacun de trouver où cocher.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = highlights, onCheckedChange = null)
                }
                Text("Mode de jeu")
                Column(Modifier.selectableGroup()) {
                    GameMode.entries.forEach { m ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(selected = mode == m, onClick = { mode = m }, role = Role.RadioButton)
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = mode == m, onClick = null)
                            Column(Modifier.padding(start = 8.dp)) {
                                Text(m.label, fontWeight = FontWeight.Bold)
                                Text(
                                    m.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                if (mode.mixColors) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = allowDuplicates, onValueChange = { allowDuplicates = it }, role = Role.Switch),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Doublons autorisés", fontWeight = FontWeight.Bold)
                            Text(
                                if (allowDuplicates) "Une même case (ex. 3 rouge) peut apparaître plusieurs fois."
                                else "Chaque case (ex. 3 rouge) n'apparaît qu'une seule fois.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = allowDuplicates, onCheckedChange = null)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(name ?: "", mode, allowDuplicates, timed, highlights) }) { Text("Créer") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}
