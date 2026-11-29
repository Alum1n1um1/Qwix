package com.example.qwix

import com.example.qwix.model.Cell
import com.example.qwix.model.Dice
import com.example.qwix.model.Game
import com.example.qwix.model.GameMode
import com.example.qwix.model.GameRuleException
import com.example.qwix.model.LayoutCell
import com.example.qwix.model.GameStatus
import com.example.qwix.model.PlayerStep
import com.example.qwix.model.QwixColor
import com.example.qwix.model.QwixRules
import com.example.qwix.model.ScoreSheet
import com.example.qwix.model.SheetLayout
import com.example.qwix.model.TurnPhase
import com.example.qwix.model.gameFromMap
import com.example.qwix.model.toMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QwixRulesTest {

    private val a = "alice"
    private val b = "bob"

    private val t0 = 1_000_000L

    private fun startedGame(timed: Boolean = false): Game {
        val g = Game(id = "g", name = "Test", hostId = a, players = listOf(a), playerNames = mapOf(a to "Alice"), timed = timed)
        return QwixRules.start(QwixRules.join(g, b, "Bob"), a, t0)
    }

    /** Simule un lancer avec des dés connus. */
    private fun Game.withDice(dice: Dice) =
        copy(phase = TurnPhase.DECIDE, dice = dice, deadline = t0 + QwixRules.TURN_MS, colorDeadline = 0L)

    @Test
    fun rowPoints_isTriangular() {
        assertEquals(0, QwixRules.rowPoints(0))
        assertEquals(15, QwixRules.rowPoints(5))
        assertEquals(78, QwixRules.rowPoints(12))
    }

    @Test
    fun canCross_respectsDirectionAndOrder() {
        var sheet = QwixRules.crossOnSheet(ScoreSheet(), QwixColor.RED, 6)
        assertFalse(QwixRules.canCross(sheet, QwixColor.RED, 5, emptyList()))
        assertFalse(QwixRules.canCross(sheet, QwixColor.RED, 6, emptyList()))
        assertTrue(QwixRules.canCross(sheet, QwixColor.RED, 7, emptyList()))

        sheet = QwixRules.crossOnSheet(sheet, QwixColor.GREEN, 9)
        assertTrue(QwixRules.canCross(sheet, QwixColor.GREEN, 8, emptyList()))
        assertFalse(QwixRules.canCross(sheet, QwixColor.GREEN, 10, emptyList()))
        assertFalse(QwixRules.canCross(sheet, QwixColor.BLUE, 7, listOf(QwixColor.BLUE)))
    }

    @Test
    fun lastNumber_needsFiveCrosses_andLocksRow() {
        var sheet = ScoreSheet()
        listOf(2, 3, 4, 5).forEach { sheet = QwixRules.crossOnSheet(sheet, QwixColor.YELLOW, it) }
        assertFalse(QwixRules.canCross(sheet, QwixColor.YELLOW, 12, emptyList()))
        sheet = QwixRules.crossOnSheet(sheet, QwixColor.YELLOW, 6)
        assertTrue(QwixRules.canCross(sheet, QwixColor.YELLOW, 12, emptyList()))
        sheet = QwixRules.crossOnSheet(sheet, QwixColor.YELLOW, 12)
        assertTrue(sheet.row(QwixColor.YELLOW).locked)
        assertEquals(7, sheet.row(QwixColor.YELLOW).count) // 6 croix + cadenas
    }

    @Test
    fun activePlayerPassingEverything_getsPenalty_andTurnAdvances() {
        var g = startedGame()
        assertEquals(PlayerStep.ROLL, QwixRules.stepOf(g, a))
        assertEquals(PlayerStep.WAIT_ROLL, QwixRules.stepOf(g, b))

        g = QwixRules.roll(g, a)
        assertEquals(PlayerStep.WHITE, QwixRules.stepOf(g, a))
        assertEquals(PlayerStep.WHITE, QwixRules.stepOf(g, b))

        g = QwixRules.pass(g, a)
        assertEquals(PlayerStep.COLOR, QwixRules.stepOf(g, a))
        g = QwixRules.pass(g, a)
        assertEquals(PlayerStep.WAIT_OTHERS, QwixRules.stepOf(g, a))
        g = QwixRules.pass(g, b)

        assertEquals(1, g.sheetOf(a).penalties)
        assertEquals(0, g.sheetOf(b).penalties)
        assertEquals(b, g.currentPlayerId)
        assertEquals(TurnPhase.ROLL, g.phase)
    }

    @Test
    fun whiteAndColorSteps_crossCells_noPenalty() {
        var g = startedGame().withDice(Dice(white1 = 3, white2 = 4, red = 5, yellow = 1, green = 6, blue = 2))
        assertEquals(
            setOf(Cell(QwixColor.RED, 7), Cell(QwixColor.YELLOW, 7), Cell(QwixColor.GREEN, 7), Cell(QwixColor.BLUE, 7)),
            QwixRules.whiteCells(g, a)
        )
        g = QwixRules.cross(g, a, QwixColor.RED, 7)
        g = QwixRules.cross(g, b, QwixColor.GREEN, 7)
        // Étape couleur : rouge 3+5=8 ou 4+5=9 (à droite du 7, donc autorisé)
        assertTrue(Cell(QwixColor.RED, 9) in QwixRules.allowedCells(g, a))
        assertFalse(Cell(QwixColor.RED, 6) in QwixRules.allowedCells(g, a))
        g = QwixRules.cross(g, a, QwixColor.RED, 9)

        assertEquals(listOf(7, 9), g.sheetOf(a).row(QwixColor.RED).crossed)
        assertEquals(0, g.sheetOf(a).penalties)
        assertEquals(b, g.currentPlayerId)
    }

    @Test(expected = GameRuleException::class)
    fun nonActivePlayer_cannotRoll() {
        QwixRules.roll(startedGame(), b)
    }

    @Test
    fun twoLockedRows_endGame() {
        var sheetA = ScoreSheet()
        listOf(2, 3, 4, 5, 6).forEach { sheetA = QwixRules.crossOnSheet(sheetA, QwixColor.RED, it) }
        var sheetB = ScoreSheet()
        listOf(2, 3, 4, 5, 6).forEach { sheetB = QwixRules.crossOnSheet(sheetB, QwixColor.YELLOW, it) }
        var g = startedGame()
        g = g.copy(sheets = mapOf(a to sheetA, b to sheetB))
            .withDice(Dice(white1 = 6, white2 = 6, red = 6, yellow = 1, green = 1, blue = 1))
        g = QwixRules.cross(g, a, QwixColor.RED, 12)    // somme blanche 12 → verrouille rouge
        assertEquals(GameStatus.PLAYING, g.status)
        g = QwixRules.cross(g, b, QwixColor.YELLOW, 12) // même phase → verrouille jaune
        // Fin dès la fin de la phase 1 : le joueur actif ne joue pas sa phase 2.
        assertEquals(GameStatus.FINISHED, g.status)
        assertEquals(listOf(QwixColor.RED, QwixColor.YELLOW), g.lockedRows)
        assertEquals(0, g.sheetOf(a).penalties)
    }

    @Test
    fun fourPenalties_endGame() {
        var g = startedGame()
        g = g.copy(sheets = g.sheets + (a to ScoreSheet(penalties = 3)))
        g = QwixRules.roll(g, a)
        g = QwixRules.pass(QwixRules.pass(g, a), a)
        g = QwixRules.pass(g, b)
        assertEquals(GameStatus.FINISHED, g.status)
        assertEquals(b, QwixRules.ranking(g).first().first)
    }

    @Test
    fun leave_waitingGame_transfersHost_andDeletesWhenEmpty() {
        val g = QwixRules.join(Game(hostId = a, players = listOf(a)), b, "Bob")
        val afterA = QwixRules.leave(g, a)!!
        assertEquals(b, afterA.hostId)
        assertNull(QwixRules.leave(afterA, b))
    }

    @Test
    fun mapper_roundTrip() {
        var g = startedGame().withDice(Dice(1, 2, 3, 4, 5, 6))
        g = QwixRules.cross(g, a, QwixColor.BLUE, 3, t0).copy(
            lockedRows = listOf(QwixColor.GREEN),
            createdAt = 42L,
            mode = GameMode.MIXED_ALL,
            timed = true,
            colorDeadline = 123L,
            pendingColor = Cell(QwixColor.YELLOW, 9),
            layout = QwixRules.generateLayout(GameMode.MIXED_ALL, random = Random(7))
        )
        assertEquals(g, gameFromMap(g.id, g.toMap()))
        // Une ancienne partie sans layout retombe sur la feuille classique.
        assertEquals(SheetLayout.NORMAL, gameFromMap("old", g.toMap() - "layout").layout)
    }

    @Test
    fun activePlayer_canSkipWhiteStep_andCrossColorDirectly() {
        var g = startedGame().withDice(Dice(white1 = 3, white2 = 4, red = 5, yellow = 1, green = 6, blue = 2))
        // À l'étape 1, le joueur actif voit aussi les combinaisons couleur (rouge 3+5=8)...
        assertTrue(Cell(QwixColor.RED, 8) in QwixRules.allowedCells(g, a))
        // ... mais pas les autres joueurs.
        assertFalse(Cell(QwixColor.RED, 8) in QwixRules.allowedCells(g, b))
        g = QwixRules.cross(g, a, QwixColor.RED, 8, t0)
        assertEquals(PlayerStep.WAIT_OTHERS, QwixRules.stepOf(g, a))
        // Choix mis en attente tant que b n'a pas fini la phase 1.
        assertEquals(Cell(QwixColor.RED, 8), g.pendingColor)
        assertTrue(g.sheetOf(a).row(QwixColor.RED).crossed.isEmpty())
        g = QwixRules.pass(g, b, t0)
        assertEquals(listOf(8), g.sheetOf(a).row(QwixColor.RED).crossed)
        assertEquals(0, g.sheetOf(a).penalties) // a coché en phase 2 seulement : pas de pénalité
        assertEquals(b, g.currentPlayerId)
    }

    @Test
    fun activePlayer_crossingOnlyWhite_noPenalty() {
        var g = startedGame().withDice(Dice(white1 = 3, white2 = 4, red = 5, yellow = 1, green = 6, blue = 2))
        g = QwixRules.cross(g, a, QwixColor.RED, 7, t0)
        g = QwixRules.pass(g, a, t0)
        g = QwixRules.pass(g, b, t0)
        assertEquals(0, g.sheetOf(a).penalties)
    }

    @Test
    fun timeouts_countAsNotPlaying() {
        var g = startedGame(timed = true)
        assertEquals(t0 + QwixRules.ROLL_MS, g.deadline)
        // Avant l'échéance : rien ne change.
        assertTrue(QwixRules.applyTimeouts(g, t0 + 1_000) === g)
        // Lancer automatique.
        val t1 = t0 + QwixRules.ROLL_MS
        g = QwixRules.applyTimeouts(g, t1, Random(1))
        assertEquals(TurnPhase.DECIDE, g.phase)
        assertEquals(t1 + QwixRules.TURN_MS, g.deadline)
        // b coche vite, a ne fait rien : l'étape blanche expire, a passe à l'étape couleur.
        val sum = QwixRules.whiteSum(g.dice)
        g = QwixRules.cross(g, b, QwixColor.RED, sum, t1 + 1_000)
        val t2 = t1 + QwixRules.TURN_MS
        g = QwixRules.applyTimeouts(g, t2)
        assertEquals(PlayerStep.COLOR, QwixRules.stepOf(g, a))
        assertEquals(t2 + QwixRules.TURN_MS, g.colorDeadline)
        // L'étape couleur expire : fin du tour, a n'a rien coché → pénalité.
        g = QwixRules.applyTimeouts(g, t2 + QwixRules.TURN_MS)
        assertEquals(1, g.sheetOf(a).penalties)
        assertEquals(b, g.currentPlayerId)
        assertEquals(TurnPhase.ROLL, g.phase)
    }

    @Test
    fun untimedGame_hasNoDeadlines_andNeverTimesOut() {
        var g = startedGame()
        assertEquals(0L, g.deadline)
        assertNull(QwixRules.nextDeadline(g))
        assertTrue(QwixRules.applyTimeouts(g, t0 + 10 * QwixRules.TURN_MS) === g)
        g = QwixRules.roll(g, a, t0)
        g = QwixRules.pass(g, a, t0)
        assertEquals(0L, g.deadline)
        assertEquals(0L, g.colorDeadline)
        assertNull(QwixRules.myDeadline(g, a))
    }

    @Test
    fun generateLayout_respectsMode() {
        val rnd = Random(42)
        val colors = QwixRules.generateLayout(GameMode.MIXED_COLORS, random = rnd)
        QwixColor.entries.forEach { row ->
            assertEquals(row.numbers, colors.row(row).map { it.value })
            assertEquals(row, colors.row(row).last().color) // le cadenas garde la couleur de la ligne
        }
        // Chaque couleur reste présente 11 fois sur la feuille.
        val all = QwixColor.entries.flatMap { colors.row(it) }
        QwixColor.entries.forEach { c -> assertEquals(11, all.count { it.color == c }) }

        val numbers = QwixRules.generateLayout(GameMode.MIXED_NUMBERS, random = rnd)
        QwixColor.entries.forEach { row ->
            assertTrue(numbers.row(row).all { it.color == row })
            assertEquals((2..12).toSet(), numbers.row(row).map { it.value }.toSet())
        }
        assertEquals(SheetLayout.NORMAL, QwixRules.generateLayout(GameMode.NORMAL, random = rnd))
    }

    @Test
    fun mixedColors_colorComboOnlyMatchesCellColor() {
        // Ligne rouge dont la case 8 est bleue.
        val redRow = QwixColor.RED.numbers.map { LayoutCell(if (it == 8) QwixColor.BLUE else QwixColor.RED, it) }
        val layout = SheetLayout(SheetLayout.NORMAL.rows + (QwixColor.RED to redRow))
        val g = startedGame().copy(layout = layout)
            .withDice(Dice(white1 = 3, white2 = 3, red = 1, yellow = 6, green = 6, blue = 5))
        val cells = QwixRules.colorCells(g, a)
        assertTrue(Cell(QwixColor.RED, 8) in cells)    // case bleue de la ligne rouge : dé bleu 3+5
        assertTrue(Cell(QwixColor.BLUE, 8) in cells)   // case bleue de la ligne bleue : dé bleu 3+5
        assertTrue(Cell(QwixColor.RED, 4) in cells)    // case rouge : dé rouge 3+1
        assertFalse(Cell(QwixColor.GREEN, 8) in cells) // case verte : aucun dé vert ne donne 8
        // Cocher la case bleue de la ligne rouge avance bien dans la ligne rouge.
        val sheet = QwixRules.crossOnSheet(ScoreSheet(), QwixColor.RED, 8, layout)
        assertFalse(QwixRules.canCross(sheet, QwixColor.RED, 7, emptyList(), layout))
    }

    @Test
    fun gameEndingDuringPhase1_dropsPendingPhase2_andNoPenalty() {
        var sheetB = ScoreSheet()
        listOf(2, 3, 4, 5, 6).forEach { sheetB = QwixRules.crossOnSheet(sheetB, QwixColor.YELLOW, it) }
        var g = startedGame()
        g = g.copy(sheets = mapOf(a to ScoreSheet(), b to sheetB), lockedRows = listOf(QwixColor.GREEN))
            .withDice(Dice(white1 = 6, white2 = 6, red = 1, yellow = 1, green = 0, blue = 1))
        // a choisit directement sa phase 2 (rouge 6+1=7), b verrouille la 2e ligne en phase 1.
        g = QwixRules.cross(g, a, QwixColor.RED, 7, t0)
        g = QwixRules.cross(g, b, QwixColor.YELLOW, 12, t0)
        assertEquals(GameStatus.FINISHED, g.status)
        assertTrue(g.sheetOf(a).row(QwixColor.RED).crossed.isEmpty()) // phase 2 non jouée
        assertEquals(0, g.sheetOf(a).penalties)
    }

    @Test
    fun activeWaitsForPhase1_thenPlaysPhase2() {
        var g = startedGame().withDice(Dice(white1 = 3, white2 = 4, red = 5, yellow = 1, green = 6, blue = 2))
        g = QwixRules.pass(g, a, t0)                      // a passe sa phase 1
        assertEquals(PlayerStep.COLOR, QwixRules.stepOf(g, a))
        g = QwixRules.cross(g, a, QwixColor.RED, 9, t0)   // choix de phase 2 avant que b ait fini
        assertEquals(TurnPhase.DECIDE, g.phase)
        g = QwixRules.cross(g, b, QwixColor.RED, 7, t0)
        assertEquals(listOf(9), g.sheetOf(a).row(QwixColor.RED).crossed)
        assertEquals(b, g.currentPlayerId)
    }

    @Test
    fun noDuplicates_eachColorValuePairOnce() {
        listOf(GameMode.MIXED_COLORS, GameMode.MIXED_ALL).forEach { mode ->
            repeat(20) { seed ->
                val layout = QwixRules.generateLayout(mode, allowDuplicates = false, random = Random(seed))
                val all = QwixColor.entries.flatMap { layout.row(it) }
                assertEquals(44, all.toSet().size) // 4 couleurs × 11 nombres, tous différents
                QwixColor.entries.forEach { row ->
                    assertEquals(row, layout.row(row).last().color)
                    assertEquals((2..12).toSet(), layout.row(row).map { it.value }.toSet())
                }
            }
        }
        // Avec doublons autorisés, un même couple peut apparaître plusieurs fois.
        val withDup = (0 until 20).any { seed ->
            val l = QwixRules.generateLayout(GameMode.MIXED_COLORS, allowDuplicates = true, random = Random(seed))
            QwixColor.entries.flatMap { l.row(it) }.toSet().size < 44
        }
        assertTrue(withDup)
    }

    @Test
    fun closingRow_givesLockBonusToEveryPlayerWithFiveCrosses() {
        var sheetA = ScoreSheet()
        listOf(2, 3, 4, 5, 6).forEach { sheetA = QwixRules.crossOnSheet(sheetA, QwixColor.RED, it) }
        var sheetB = ScoreSheet()
        listOf(2, 3, 4, 5, 7).forEach { sheetB = QwixRules.crossOnSheet(sheetB, QwixColor.RED, it) }
        var g = startedGame()
        g = g.copy(sheets = mapOf(a to sheetA, b to sheetB))
            .withDice(Dice(white1 = 6, white2 = 6, red = 1, yellow = 1, green = 1, blue = 1))
        g = QwixRules.cross(g, a, QwixColor.RED, 12, t0) // a ferme la ligne rouge
        g = QwixRules.pass(g, b, t0)                     // b ne coche rien
        g = QwixRules.pass(g, a, t0)                     // phase 2
        assertEquals(listOf(QwixColor.RED), g.lockedRows)
        assertEquals(7, g.sheetOf(a).row(QwixColor.RED).count) // 6 croix + cadenas
        assertTrue(g.sheetOf(b).row(QwixColor.RED).locked)     // b a 5 croix : bonus aussi
        assertEquals(6, g.sheetOf(b).row(QwixColor.RED).count)
    }
}
