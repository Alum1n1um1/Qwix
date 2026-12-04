package com.example.qwix

import com.example.qwix.model.Game
import com.example.qwix.model.GameStatus
import com.example.qwix.model.PlayerStats
import com.example.qwix.model.QwixColor
import com.example.qwix.model.RowState
import com.example.qwix.model.ScoreSheet
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerStatsTest {

    /** Feuille avec [n] croix dans la ligne [color] : score = n(n+1)/2. */
    private fun sheet(color: QwixColor, n: Int) =
        ScoreSheet(rows = QwixColor.entries.associateWith { if (it == color) RowState((2 until 2 + n).toList()) else RowState() })

    private fun game(status: GameStatus, vararg sheets: Pair<String, ScoreSheet>) = Game(
        status = status,
        players = sheets.map { it.first },
        sheets = sheets.toMap()
    )

    @Test
    fun noGames_emptyStats() {
        val s = PlayerStats.compute("a", emptyList())
        assertEquals(0, s.gamesPlayed)
        assertEquals(0.0, s.winRate, 0.0)
    }

    @Test
    fun computesStats_ignoringUnfinishedGames() {
        val games = listOf(
            // a gagne 10 à 3
            game(GameStatus.FINISHED, "a" to sheet(QwixColor.RED, 4), "b" to sheet(QwixColor.RED, 2)),
            // a perd 6 à 15
            game(GameStatus.FINISHED, "a" to sheet(QwixColor.BLUE, 3), "c" to sheet(QwixColor.BLUE, 5), "b" to ScoreSheet()),
            // égalité 1-1 : victoire pour a
            game(GameStatus.FINISHED, "a" to sheet(QwixColor.GREEN, 1), "d" to sheet(QwixColor.GREEN, 1)),
            // partie en cours : ignorée
            game(GameStatus.PLAYING, "a" to sheet(QwixColor.RED, 10), "e" to ScoreSheet())
        )
        val s = PlayerStats.compute("a", games)
        assertEquals(3, s.gamesPlayed)
        assertEquals(2, s.wins)
        assertEquals(2.0 / 3, s.winRate, 1e-9)
        assertEquals(17.0 / 3, s.averageScore, 1e-9)
        assertEquals(10.0 / 3, s.averageByColor[QwixColor.RED]!!, 1e-9)
        assertEquals(6.0 / 3, s.averageByColor[QwixColor.BLUE]!!, 1e-9)
        assertEquals(0.0, s.averageByColor[QwixColor.YELLOW]!!, 1e-9)
        assertEquals(3, s.opponents) // b, c, d (pas e : partie non terminée)
    }
}
