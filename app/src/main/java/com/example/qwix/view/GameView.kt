package com.example.qwix.view

import androidx.compose.foundation.clickable

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import com.example.qwix.ui.theme.BothPhasesHighlight
import com.example.qwix.ui.theme.Phase1Highlight
import com.example.qwix.utils.rememberIsOnline
import com.example.qwix.ui.theme.Phase2Highlight
import com.example.qwix.ui.theme.textColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.qwix.model.Game
import com.example.qwix.model.GameStatus
import com.example.qwix.model.PlayerStep
import com.example.qwix.model.QwixColor
import com.example.qwix.model.QwixRules
import com.example.qwix.model.ScoreSheet
import com.example.qwix.model.TurnPhase
import com.example.qwix.ui.components.DieFace
import com.example.qwix.ui.components.ScoreSheetView
import com.example.qwix.ui.theme.mainColor
import com.example.qwix.viewmodel.GameViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(vm: GameViewModel, onOpenStats: (String) -> Unit, onBack: () -> Unit) {
    val game by vm.game.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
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
                        Text(game?.name ?: "Partie", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!online) OfflineLabel()
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour aux parties")
                    }
                },
                actions = {
                    if (game != null && game?.status != GameStatus.FINISHED) {
                        IconButton(onClick = { confirmLeave = true }) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Quitter la partie")
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val g = game
            when {
                g == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                g.status == GameStatus.WAITING -> WaitingRoom(g, vm.myUid, onStart = vm::startGame)
                g.status == GameStatus.PLAYING -> PlayingContent(g, vm)
                else -> FinishedContent(g, vm.myUid, onOpenStats = onOpenStats, onBack = onBack)
            }
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Quitter la partie ?") },
            text = { Text("Tu ne pourras pas revenir dans cette partie.") },
            confirmButton = {
                Button(onClick = {
                    confirmLeave = false
                    vm.leave(onLeft = onBack)
                }) { Text("Quitter") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) { Text("Annuler") }
            }
        )
    }
}

// ---------------------------------------------------------------- Salle d'attente

@Composable
private fun WaitingRoom(game: Game, myUid: String, onStart: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Joueurs (${game.players.size}) · Mode : ${game.mode.label}" +
                (if (game.timed) " · avec chrono" else " · sans chrono") +
                if (game.highlights) "" else " · sans surbrillance",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                game.players.forEach { uid ->
                    Text(
                        buildString {
                            append(game.nameOf(uid))
                            if (uid == game.hostId) append("  (hôte)")
                            if (uid == myUid) append("  — toi")
                        }
                    )
                }
            }
        }
        Text("Feuille de la partie", style = MaterialTheme.typography.titleSmall)
        ScoreSheetView(
            sheet = ScoreSheet(),
            layout = game.layout,
            lockedRows = emptyList(),
            onCellClick = { _, _ -> }
        )
        if (game.hostId == myUid) {
            var confirmSolo by rememberSaveable { mutableStateOf(false) }
            if (confirmSolo) {
                AlertDialog(
                    onDismissRequest = { confirmSolo = false },
                    title = { Text("Jouer seul ?") },
                    text = {
                        Text("Tu es le seul joueur de cette partie : personne ne pourra la rejoindre une fois lancée. " +
                            "Elle comptera quand même dans tes statistiques.")
                    },
                    confirmButton = {
                        Button(onClick = {
                            confirmSolo = false
                            onStart()
                        }) { Text("Lancer quand même") }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmSolo = false }) { Text("Attendre") }
                    }
                )
            }
            Button(
                onClick = { if (game.players.size == 1) confirmSolo = true else onStart() },
                enabled = game.players.size >= QwixRules.MIN_PLAYERS_TO_START,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Text("Lancer la partie", modifier = Modifier.padding(start = 8.dp))
            }
        } else {
            Text("En attente que ${game.nameOf(game.hostId)} lance la partie…")
        }
    }
}

// ---------------------------------------------------------------- Partie en cours

@Composable
private fun PlayingContent(game: Game, vm: GameViewModel) {
    val me = vm.myUid
    val step = QwixRules.stepOf(game, me)
    val now by vm.now.collectAsStateWithLifecycle()
    val isActive = game.currentPlayerId == me

    // Cases jouables : phase 1 (somme blanche) et phase 2 (blanc + couleur), en surbrillances distinctes.
    // Sans surbrillance (choix de l'hôte), rien n'est mis en évidence : les coups restent validés par les règles.
    val phase1 = if (game.highlights && step == PlayerStep.WHITE) QwixRules.whiteCells(game, me) else emptySet()
    val colorNow = when {
        !game.highlights -> emptySet()
        step == PlayerStep.COLOR -> QwixRules.colorCells(game, me)
        step == PlayerStep.WHITE && isActive -> QwixRules.colorCells(game, me)
        else -> emptySet()
    }
    // Jouable avec les dés blancs ET avec blanc + couleur (ex. 12 vert avec 6-6 blancs et 6 vert).
    val both = phase1 intersect colorNow
    val phase2 = colorNow - phase1

    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DiceRow(game)
            StepBanner(game, me, step, now)
            ScoreSheetView(
                sheet = game.sheetOf(me),
                layout = game.layout,
                lockedRows = game.lockedRows,
                phase1Cells = phase1,
                phase2Cells = phase2,
                bothCells = both,
                clickAll = !game.highlights && (step == PlayerStep.WHITE || step == PlayerStep.COLOR),
                pendingCell = if (isActive) game.pendingColor else null,
                onCellClick = vm::cross
            )
            if (phase1.isNotEmpty() || phase2.isNotEmpty()) {
                HighlightLegend((phase1 - both).isNotEmpty(), phase2.isNotEmpty(), both.isNotEmpty())
            }
            when (step) {
                PlayerStep.ROLL -> Button(onClick = vm::roll, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Text("Lancer les dés", modifier = Modifier.padding(start = 8.dp))
                }
                PlayerStep.WHITE -> OutlinedButton(onClick = vm::pass, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isActive) "Passer la phase 1" else "Passer")
                }
                PlayerStep.COLOR -> OutlinedButton(onClick = vm::pass, modifier = Modifier.fillMaxWidth()) {
                    Text("Passer la phase 2")
                }
                else -> {}
            }
        }
        // Scores : toujours en bas, position et taille fixes.
        ScoreBoard(game, me)
    }
}

@Composable
private fun HighlightLegend(showPhase1: Boolean, showPhase2: Boolean, showBoth: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (showPhase1) LegendItem(Phase1Highlight, Color.Black, "Phase 1")
        if (showPhase2) LegendItem(Phase2Highlight, Color.White, "Phase 2")
        if (showBoth) LegendItem(BothPhasesHighlight, Color.Black, "Phase 1 ou 2")
    }
}

@Composable
private fun LegendItem(background: Color, border: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(16.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(background)
                .border(2.dp, if (border == Color.White) Color.Gray else border, RoundedCornerShape(3.dp))
        )
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun DiceRow(game: Game) {
    // Hauteur fixe : la grille ne bouge pas, que les dés soient lancés ou non.
    Box(Modifier.fillMaxWidth().height(DiceRowHeight), contentAlignment = Alignment.Center) {
        DiceRowContent(game)
    }
}

private val DiceRowHeight = 48.dp
private val StepBannerHeight = 112.dp

@Composable
private fun DiceRowContent(game: Game) {
    val dice = game.dice
    if (!dice.rolled) {
        Text("Les dés n'ont pas encore été lancés.", style = MaterialTheme.typography.bodyMedium)
        return
    }
    // En phase ROLL, ce sont les dés du tour précédent : on les estompe.
    val alpha = if (game.phase == TurnPhase.ROLL) 0.4f else 1f
    Row(
        modifier = Modifier.fillMaxWidth().alpha(alpha),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DieFace(dice.white1, Color.White, Color.Black)
        DieFace(dice.white2, Color.White, Color.Black)
        Box(Modifier.width(4.dp))
        QwixColor.entries.forEach { color ->
            val v = dice.of(color)
            if (v > 0) DieFace(v, color.mainColor(), Color.White, dieSize = 38.dp)
        }
    }
}

@Composable
private fun StepBanner(game: Game, me: String, step: PlayerStep, now: Long) {
    val active = game.currentPlayerId
    val title = "Au tour de " + (active?.let(game::nameOf) ?: "?") + if (active == me) " (toi)" else ""
    val sum = QwixRules.whiteSum(game.dice)
    val detail = when (step) {
        PlayerStep.ROLL -> "Lance les dés."
        PlayerStep.WAIT_ROLL -> "Attends le lancer de dés."
        PlayerStep.WHITE ->
            if (active == me) "Phase 1 : coche $sum, choisis directement ta phase 2, ou passe."
            else "Coche $sum, ou passe."
        PlayerStep.COLOR -> "Phase 2 : coche un dé blanc + un dé de couleur, ou passe."
        PlayerStep.WAIT_OTHERS -> {
            val waiting = game.players.filter { it !in game.whiteDone }.map(game::nameOf) +
                (if (!game.colorDone && active in game.whiteDone) listOfNotNull(active?.let(game::nameOf)) else emptyList())
            buildString {
                append("Attends : ").append(waiting.distinct().joinToString(", "))
                if (active == me && game.pendingColor != null) append(" · ta phase 2 sera jouée ensuite")
            }
        }
        PlayerStep.NONE -> ""
    }
    val myTurn = step == PlayerStep.ROLL || step == PlayerStep.WHITE || step == PlayerStep.COLOR
    // Hauteur fixe : la grille garde sa position quel que soit le message.
    Card(
        modifier = Modifier.fillMaxWidth().height(StepBannerHeight),
        colors = CardDefaults.cardColors(
            containerColor = if (myTurn) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodyMedium, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            // Mon chrono si je dois agir, sinon celui du joueur attendu.
            val deadline = QwixRules.myDeadline(game, me) ?: QwixRules.nextDeadline(game)
            if (deadline != null) {
                val total = QwixRules.currentChoiceDuration(game)
                val remaining = (deadline - now).coerceIn(0L, total)
                val barColor = if (remaining <= 5_000L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(
                        progress = { remaining.toFloat() / total },
                        color = barColor,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${(remaining + 999) / 1000} s",
                        style = MaterialTheme.typography.labelLarge,
                        color = barColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(44.dp).padding(start = 8.dp)
                    )
                }
            }
        }
    }
}

/** Hauteur fixe du tableau des scores (les joueurs défilent à l'intérieur s'ils sont nombreux). */
private val ScoreBoardHeight = 168.dp

@Composable
private fun ScoreBoard(game: Game, me: String) {
    Card(
        modifier = Modifier.fillMaxWidth().height(ScoreBoardHeight).padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
            ScoreRow(
                first = { Text("Joueurs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) },
                counts = QwixColor.entries.map { c -> { Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(c.mainColor())) } },
                penalties = { Text("✕", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) },
                score = { Text("Pts", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            LazyColumn(Modifier.weight(1f)) {
                items(game.players, key = { it }) { uid ->
                    val sheet = game.sheetOf(uid)
                    val isActive = uid == game.currentPlayerId && game.status == GameStatus.PLAYING
                    val done = game.phase == TurnPhase.DECIDE && uid in game.whiteDone &&
                        (!isActive || game.colorDone)
                    ScoreRow(
                        first = {
                            Text(
                                (if (isActive) "🎲 " else "") + game.nameOf(uid) +
                                    (if (uid == me) " (toi)" else "") + if (done) " ✓" else "",
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        counts = QwixColor.entries.map { c ->
                            { Text("${sheet.row(c).count}", color = c.textColor(), fontWeight = FontWeight.Bold) }
                        },
                        penalties = { Text("${sheet.penalties}", color = MaterialTheme.colorScheme.error) },
                        score = { Text("${QwixRules.score(sheet)}", fontWeight = FontWeight.Bold) }
                    )
                }
            }
        }
    }
}

/** Ligne du tableau des scores à colonnes de largeur fixe : rien ne bouge quand les nombres changent. */
@Composable
private fun ScoreRow(
    first: @Composable () -> Unit,
    counts: List<@Composable () -> Unit>,
    penalties: @Composable () -> Unit,
    score: @Composable () -> Unit
) {
    Row(Modifier.fillMaxWidth().height(26.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { first() }
        counts.forEach { Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) { it() } }
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) { penalties() }
        Box(Modifier.width(44.dp), contentAlignment = Alignment.CenterEnd) { score() }
    }
}

// ---------------------------------------------------------------- Fin de partie

@Composable
private fun FinishedContent(game: Game, me: String, onOpenStats: (String) -> Unit, onBack: () -> Unit) {
    val ranking = QwixRules.ranking(game)
    Column(Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Partie terminée !", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ranking.forEachIndexed { i, (uid, score) ->
                    Row(Modifier.fillMaxWidth().clickable { onOpenStats(uid) }) {
                        Text(
                            (if (i == 0) "🏆 " else "${i + 1}. ") + game.nameOf(uid) + if (uid == me) " (toi)" else "",
                            modifier = Modifier.weight(1f),
                            fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal
                        )
                        Text("$score pts", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Text("Touche un joueur pour voir ses statistiques.", style = MaterialTheme.typography.bodySmall)
        if (game.lastEvent.isNotBlank()) Text(game.lastEvent, style = MaterialTheme.typography.bodySmall)
        if (me in game.players) {
            Text("Ta feuille", style = MaterialTheme.typography.titleSmall)
            ScoreSheetView(
                sheet = game.sheetOf(me),
                layout = game.layout,
                lockedRows = game.lockedRows,
                onCellClick = { _, _ -> }
            )
        }
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Retour aux parties") }
    }
        // Même tableau qu'en cours de partie : croix par ligne, pénalités et score de chacun.
        ScoreBoard(game, me)
    }
}

/** Indique dans la barre du haut que l'appareil n'a plus Internet. */
@Composable
fun OfflineLabel() {
    Text(
        "⚠ Hors connexion",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.error,
        fontWeight = FontWeight.Bold
    )
}
