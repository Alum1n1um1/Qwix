package com.example.qwix.view

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.qwix.model.PlayerStats
import com.example.qwix.model.QwixColor
import com.example.qwix.ui.theme.mainColor
import com.example.qwix.utils.Session
import com.example.qwix.viewmodel.StatsViewModel
import java.util.Locale

/** Statistiques d'un joueur, calculées sur ses parties terminées. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(vm: StatsViewModel, onBack: () -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val pseudo by vm.pseudo.collectAsStateWithLifecycle()
    val mine = vm.uid == Session.uid

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (mine) "Mes statistiques" else "Stats de ${pseudo.ifBlank { "…" }}",
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val s = stats
            when {
                s == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                s.gamesPlayed == 0 -> Text(
                    "Aucune partie terminée pour l'instant.",
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )
                else -> StatsContent(s)
            }
        }
    }
}

private fun Double.fmt(): String = String.format(Locale.FRANCE, "%.1f", this)

@Composable
private fun StatsContent(s: PlayerStats) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StatLine("Parties jouées", "${s.gamesPlayed}")
                StatLine("Victoires", "${s.wins}")
                StatLine("Taux de victoire", "${(s.winRate * 100).fmt()} %")
                StatLine("Score moyen", "${s.averageScore.fmt()} pts")
                StatLine("Adversaires différents", "${s.opponents}")
            }
        }
        Text("Score moyen par couleur", style = MaterialTheme.typography.titleSmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                QwixColor.entries.forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(14.dp).background(c.mainColor(), CircleShape))
                        Text(
                            "Ligne ${c.label}",
                            modifier = Modifier.weight(1f).padding(start = 8.dp)
                        )
                        Text("${(s.averageByColor[c] ?: 0.0).fmt()} pts", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Text(
            "Calculé sur les parties terminées. En cas d'égalité, tous les premiers comptent une victoire.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row {
        Text(label, modifier = Modifier.weight(1f))
        Text(value, fontWeight = FontWeight.Bold)
    }
}
