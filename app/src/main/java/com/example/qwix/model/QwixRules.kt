package com.example.qwix.model

import kotlin.random.Random

/** Erreur "métier" dont le message peut être affiché tel quel au joueur. */
class GameRuleException(message: String) : Exception(message)

private fun fail(message: String): Nothing = throw GameRuleException(message)

/**
 * Toutes les règles du Qwixx, sous forme de fonctions pures `Game -> Game`.
 * Aucune dépendance à Firebase : c'est [Database.updateGame] qui les applique
 * dans une transaction, ce qui garantit la cohérence entre joueurs simultanés.
 * L'heure courante (`now`, epoch ms) est passée en paramètre pour rester testable.
 */
object QwixRules {
    /** 1 permet de tester seul. Pas de nombre maximum de joueurs. */
    const val MIN_PLAYERS_TO_START = 1
    const val MAX_PENALTIES = 4
    const val PENALTY_POINTS = 5
    const val LOCKS_TO_END = 2
    const val CROSSES_NEEDED_TO_LOCK = 5

    /** Parties avec chrono : durée pour lancer les dés. */
    const val ROLL_MS = 10_000L

    /** Parties avec chrono : durée de chaque phase (étape blanche, étape couleur). */
    const val TURN_MS = 30_000L

    /**
     * Délai supplémentaire avant qu'un AUTRE client fasse expirer le choix d'un joueur
     * (absorbe les petits décalages d'horloge entre appareils et gère les joueurs déconnectés).
     */
    const val TIMEOUT_GRACE_MS = 3_000L

    // ---------- Score ----------

    fun rowPoints(count: Int): Int = count * (count + 1) / 2

    fun score(sheet: ScoreSheet): Int =
        QwixColor.entries.sumOf { rowPoints(sheet.row(it).count) } - PENALTY_POINTS * sheet.penalties

    fun ranking(game: Game): List<Pair<String, Int>> =
        game.players.map { it to score(game.sheetOf(it)) }.sortedByDescending { it.second }

    // ---------- Feuille ----------

    /** Index (0..10) de la case cochée la plus à droite de la ligne, -1 si aucune. */
    fun lastCrossedIndex(sheet: ScoreSheet, row: QwixColor, layout: SheetLayout = SheetLayout.NORMAL): Int =
        sheet.row(row).crossed.maxOfOrNull { layout.indexOf(row, it) } ?: -1

    /** [color] désigne la ligne (la couleur de son cadenas). */
    fun canCross(
        sheet: ScoreSheet,
        color: QwixColor,
        value: Int,
        lockedRows: List<QwixColor>,
        layout: SheetLayout = SheetLayout.NORMAL
    ): Boolean {
        if (color in lockedRows) return false
        val index = layout.indexOf(color, value)
        if (index < 0) return false
        val row = sheet.row(color)
        if (row.locked) return false
        if (index <= lastCrossedIndex(sheet, color, layout)) return false
        if (layout.isLast(color, value) && row.crossed.size < CROSSES_NEEDED_TO_LOCK) return false
        return true
    }

    fun crossOnSheet(
        sheet: ScoreSheet,
        color: QwixColor,
        value: Int,
        layout: SheetLayout = SheetLayout.NORMAL
    ): ScoreSheet {
        val row = sheet.row(color)
        val newRow = row.copy(
            crossed = row.crossed + value,
            locked = row.locked || layout.isLast(color, value)
        )
        return sheet.copy(rows = sheet.rows + (color to newRow))
    }

    // ---------- Disposition de la feuille ----------

    /**
     * Génère la feuille de la partie selon le [mode] (identique pour tous les joueurs).
     *  - couleurs mélangées : dans chaque colonne, les 4 couleurs sont réparties au hasard entre
     *    les 4 lignes (chaque couleur reste présente 11 fois). La dernière case garde la couleur
     *    du cadenas de sa ligne. Les nombres restent dans l'ordre classique.
     *  - nombres mélangés : chaque ligne garde sa couleur mais contient 2..12 dans un ordre aléatoire.
     *  - [allowDuplicates] = false (couleurs mélangées) : chaque couple couleur/nombre n'apparaît
     *    qu'une fois sur la feuille (ex. un seul 3 rouge). Chaque nombre figure une fois par ligne,
     *    donc ses 4 cases reçoivent les 4 couleurs.
     */
    fun generateLayout(mode: GameMode, allowDuplicates: Boolean = true, random: Random = Random.Default): SheetLayout {
        if (mode == GameMode.NORMAL) return SheetLayout.NORMAL
        val rows = QwixColor.entries
        val numbers = rows.associateWith { if (mode.mixNumbers) it.numbers.shuffled(random) else it.numbers }
        val colorOf: (QwixColor, Int, Int) -> QwixColor = when {
            !mode.mixColors -> { row, _, _ -> row }
            allowDuplicates -> {
                val columns = (0 until SheetLayout.ROW_SIZE).map { col ->
                    if (col < SheetLayout.ROW_SIZE - 1) rows.shuffled(random) else rows
                }
                ({ row, col, _ -> columns[col][row.ordinal] })
            }
            else -> {
                val assigned = mutableMapOf<Pair<QwixColor, Int>, QwixColor>()
                for (v in 2..12) {
                    // La case cadenas (dernière) garde la couleur de sa ligne.
                    val fixed = rows.filter { numbers.getValue(it).last() == v }
                    fixed.forEach { assigned[it to v] = it }
                    val free = rows - fixed.toSet()
                    free.zip(free.shuffled(random)).forEach { (row, c) -> assigned[row to v] = c }
                }
                ({ row, _, v -> assigned.getValue(row to v) })
            }
        }
        return SheetLayout(rows.associateWith { row ->
            numbers.getValue(row).mapIndexed { col, v -> LayoutCell(colorOf(row, col, v), v) }
        })
    }

    // ---------- Dés ----------

    fun whiteSum(dice: Dice): Int = dice.white1 + dice.white2

    fun colorOptions(dice: Dice, color: QwixColor): Set<Int> {
        val c = dice.of(color)
        if (c == 0 || !dice.rolled) return emptySet()
        return setOf(dice.white1 + c, dice.white2 + c)
    }

    fun rollDice(lockedRows: List<QwixColor>, random: Random = Random.Default): Dice {
        fun d() = random.nextInt(1, 7)
        fun colored(c: QwixColor) = if (c in lockedRows) 0 else d()
        return Dice(
            white1 = d(),
            white2 = d(),
            red = colored(QwixColor.RED),
            yellow = colored(QwixColor.YELLOW),
            green = colored(QwixColor.GREEN),
            blue = colored(QwixColor.BLUE)
        )
    }

    // ---------- État d'un joueur ----------

    fun stepOf(game: Game, uid: String): PlayerStep {
        if (game.status != GameStatus.PLAYING || uid !in game.players) return PlayerStep.NONE
        val active = game.currentPlayerId == uid
        return when (game.phase) {
            TurnPhase.ROLL -> if (active) PlayerStep.ROLL else PlayerStep.WAIT_ROLL
            TurnPhase.DECIDE -> when {
                uid !in game.whiteDone -> PlayerStep.WHITE
                active && !game.colorDone -> PlayerStep.COLOR
                else -> PlayerStep.WAIT_OTHERS
            }
        }
    }

    /** Cases cochables avec la somme des dés blancs (quelle que soit la couleur de la case). */
    fun whiteCells(game: Game, uid: String): Set<Cell> {
        if (!game.dice.rolled) return emptySet()
        val sheet = game.sheetOf(uid)
        val sum = whiteSum(game.dice)
        return QwixColor.entries
            .filter { canCross(sheet, it, sum, game.lockedRows, game.layout) }
            .map { Cell(it, sum) }
            .toSet()
    }

    /** Lignes verrouillées, y compris celles qu'un joueur vient de fermer pendant ce tour. */
    fun lockedNow(game: Game): List<QwixColor> =
        game.lockedRows + QwixColor.entries.filter { c ->
            c !in game.lockedRows && game.players.any { game.sheetOf(it).row(c).locked }
        }

    /** Cases cochables avec un dé blanc + un dé de couleur : la case doit être de la couleur du dé. */
    fun colorCells(game: Game, uid: String): Set<Cell> {
        val sheet = game.sheetOf(uid)
        val locked = lockedNow(game)
        return QwixColor.entries.flatMap { row ->
            game.layout.row(row)
                .filter { cell -> cell.value in colorOptions(game.dice, cell.color) }
                .filter { cell -> canCross(sheet, row, cell.value, locked, game.layout) }
                .map { Cell(row, it.value) }
        }.toSet()
    }

    fun allowedCells(game: Game, uid: String): Set<Cell> = when (stepOf(game, uid)) {
        // Le joueur actif peut aussi sauter la phase 1 et choisir directement une combinaison couleur.
        PlayerStep.WHITE ->
            if (uid == game.currentPlayerId) whiteCells(game, uid) + colorCells(game, uid)
            else whiteCells(game, uid)
        PlayerStep.COLOR -> colorCells(game, uid)
        else -> emptySet()
    }

    // ---------- Chrono ----------

    /** Échéance du lancer qui commence à [now] (0 = pas de chrono). */
    private fun rollDeadline(game: Game, now: Long): Long = if (game.timed) now + ROLL_MS else 0L

    /** Échéance d'une phase qui commence à [now] (0 = pas de chrono). */
    private fun phaseDeadline(game: Game, now: Long): Long = if (game.timed) now + TURN_MS else 0L

    /** Durée totale du choix en cours, pour afficher la progression du chrono. */
    fun currentChoiceDuration(game: Game): Long = if (game.phase == TurnPhase.ROLL) ROLL_MS else TURN_MS

    /** Échéance du choix que [uid] doit faire maintenant, ou null s'il n'a rien à faire. */
    fun myDeadline(game: Game, uid: String): Long? = if (!game.timed) null else when (stepOf(game, uid)) {
        PlayerStep.ROLL, PlayerStep.WHITE -> game.deadline
        PlayerStep.COLOR -> game.colorDeadline
        else -> null
    }?.takeIf { it > 0 }

    /** Prochaine échéance de la partie, quel que soit le joueur concerné. */
    fun nextDeadline(game: Game): Long? {
        if (game.status != GameStatus.PLAYING || !game.timed) return null
        val d = when {
            game.phase == TurnPhase.ROLL -> game.deadline
            !game.players.all { it in game.whiteDone } -> game.deadline
            !game.colorDone -> game.colorDeadline
            else -> 0L
        }
        return d.takeIf { it > 0 }
    }

    /**
     * Fait expirer les choix dont l'échéance est passée à [now] : le joueur est considéré
     * comme n'ayant pas joué (en phase ROLL, les dés sont lancés automatiquement pour ne pas
     * bloquer la partie). Renvoie la partie inchangée (même instance) si rien n'a expiré.
     */
    fun applyTimeouts(game: Game, now: Long, random: Random = Random.Default): Game {
        if (game.status != GameStatus.PLAYING || !game.timed) return game
        val active = game.currentPlayerId ?: return game
        if (game.phase == TurnPhase.ROLL) {
            if (game.deadline <= 0 || now < game.deadline) return game
            return roll(game, active, now, random)
                .copy(lastEvent = "Temps écoulé : lancer automatique pour ${game.nameOf(active)}.")
        }
        var g = game
        if (g.deadline in 1..now) {
            g.players.filter { it !in g.whiteDone }.forEach { g = markWhiteDone(g, it, now) }
        }
        if (!g.colorDone && g.colorDeadline in 1..now) {
            g = g.copy(colorDone = true)
        }
        return if (g == game) game else endTurnIfReady(g, now)
    }

    /** Termine l'étape blanche de [uid] ; pour le joueur actif, démarre le chrono de l'étape couleur. */
    private fun markWhiteDone(game: Game, uid: String, now: Long): Game {
        if (uid in game.whiteDone) return game
        val startsColor = uid == game.currentPlayerId && !game.colorDone
        return game.copy(
            whiteDone = game.whiteDone + uid,
            colorDeadline = if (startsColor) phaseDeadline(game, now) else game.colorDeadline
        )
    }

    // ---------- Transitions ----------

    fun join(game: Game, uid: String, name: String): Game {
        if (uid in game.players) return game
        if (game.status != GameStatus.WAITING) fail("La partie a déjà commencé.")
        return game.copy(
            players = game.players + uid,
            playerNames = game.playerNames + (uid to name),
            sheets = game.sheets + (uid to ScoreSheet())
        )
    }

    fun start(game: Game, uid: String, now: Long = System.currentTimeMillis()): Game {
        if (game.status != GameStatus.WAITING) fail("La partie a déjà commencé.")
        if (game.hostId != uid) fail("Seul l'hôte peut lancer la partie.")
        if (game.players.size < MIN_PLAYERS_TO_START) fail("Pas assez de joueurs.")
        return game.copy(
            status = GameStatus.PLAYING,
            currentPlayerIndex = 0,
            phase = TurnPhase.ROLL,
            dice = Dice(),
            whiteDone = emptyList(),
            colorDone = false,
            pendingColor = null,
            activeCrossed = false,
            lockedRows = emptyList(),
            deadline = rollDeadline(game, now),
            colorDeadline = 0L,
            sheets = game.players.associateWith { ScoreSheet() },
            lastEvent = "La partie commence ! ${game.nameOf(game.players.first())} lance les dés."
        )
    }

    fun roll(
        game: Game,
        uid: String,
        now: Long = System.currentTimeMillis(),
        random: Random = Random.Default
    ): Game {
        if (stepOf(game, uid) != PlayerStep.ROLL) fail("Ce n'est pas à toi de lancer les dés.")
        return game.copy(
            phase = TurnPhase.DECIDE,
            dice = rollDice(game.lockedRows, random),
            whiteDone = emptyList(),
            colorDone = false,
            pendingColor = null,
            activeCrossed = false,
            deadline = phaseDeadline(game, now),
            colorDeadline = 0L,
            lastEvent = "${game.nameOf(uid)} a lancé les dés."
        )
    }

    /**
     * Coche la case ([color] = ligne). À l'étape blanche, si la case n'est pas cochable avec la
     * somme blanche mais l'est avec une combinaison blanc + couleur, le joueur actif saute la
     * phase 1 et choisit directement sa phase 2.
     * Un choix de phase 2 est mis en attente ([Game.pendingColor]) tant que les autres joueurs
     * n'ont pas fini la phase 1 : si la partie se termine pendant la phase 1, il n'est pas joué.
     */
    fun cross(
        game: Game,
        uid: String,
        color: QwixColor,
        value: Int,
        now: Long = System.currentTimeMillis()
    ): Game {
        val cell = Cell(color, value)
        val isActive = uid == game.currentPlayerId
        val updated = when (stepOf(game, uid)) {
            PlayerStep.WHITE -> when {
                cell in whiteCells(game, uid) -> {
                    val base = markWhiteDone(game, uid, now)
                    base.copy(
                        sheets = base.sheets + (uid to crossOnSheet(base.sheetOf(uid), color, value, base.layout)),
                        activeCrossed = base.activeCrossed || isActive
                    )
                }
                isActive && cell in colorCells(game, uid) ->
                    markWhiteDone(game, uid, now).copy(colorDone = true, pendingColor = cell)
                else -> fail("Tu ne peux pas cocher cette case.")
            }
            PlayerStep.COLOR -> {
                if (cell !in colorCells(game, uid)) fail("Tu ne peux pas cocher cette case.")
                game.copy(colorDone = true, pendingColor = cell)
            }
            else -> fail("Tu ne peux pas cocher maintenant.")
        }
        return endTurnIfReady(updated, now)
    }

    /** Passe l'étape en cours (le joueur actif à l'étape blanche passe ainsi à l'étape couleur). */
    fun pass(game: Game, uid: String, now: Long = System.currentTimeMillis()): Game {
        val updated = when (stepOf(game, uid)) {
            PlayerStep.WHITE -> markWhiteDone(game, uid, now)
            PlayerStep.COLOR -> game.copy(colorDone = true)
            else -> fail("Tu ne peux pas passer maintenant.")
        }
        return endTurnIfReady(updated, now)
    }

    /** Retourne null si la partie doit être supprimée (plus aucun joueur). */
    fun leave(game: Game, uid: String, now: Long = System.currentTimeMillis()): Game? {
        if (uid !in game.players) return game
        val remaining = game.players - uid
        if (remaining.isEmpty()) return null
        val newHost = if (game.hostId == uid) remaining.first() else game.hostId
        return when (game.status) {
            GameStatus.WAITING -> game.copy(
                players = remaining,
                playerNames = game.playerNames - uid,
                sheets = game.sheets - uid,
                hostId = newHost
            )
            GameStatus.PLAYING -> {
                val idx = game.players.indexOf(uid)
                val wasActive = idx == game.currentPlayerIndex
                val newIndex = when {
                    idx < game.currentPlayerIndex -> game.currentPlayerIndex - 1
                    wasActive -> idx % remaining.size
                    else -> game.currentPlayerIndex
                }
                val base = game.copy(
                    players = remaining,
                    hostId = newHost,
                    currentPlayerIndex = newIndex,
                    whiteDone = game.whiteDone - uid,
                    lastEvent = "${game.nameOf(uid)} a quitté la partie."
                )
                if (wasActive) {
                    // Le tour passe au suivant, sans pénalité.
                    base.copy(
                        phase = TurnPhase.ROLL,
                        whiteDone = emptyList(),
                        colorDone = false,
                        pendingColor = null,
                        activeCrossed = false,
                        deadline = rollDeadline(game, now),
                        colorDeadline = 0L
                    )
                } else {
                    endTurnIfReady(base, now)
                }
            }
            GameStatus.FINISHED -> game
        }
    }

    /**
     * Appelé après chaque action. Quand tout le monde a fini la phase 1 :
     *  - si 2 lignes sont verrouillées, la partie s'arrête sans phase 2 (ni pénalité) ;
     *  - sinon le choix de phase 2 en attente est appliqué (s'il n'est plus possible, le joueur
     *    actif rejoue sa phase 2), puis le tour se termine quand la phase 2 est faite.
     */
    private fun endTurnIfReady(game: Game, now: Long): Game {
        if (game.phase != TurnPhase.DECIDE) return game
        if (!game.players.all { it in game.whiteDone }) return game
        val active = game.currentPlayerId ?: return game

        if (lockedNow(game).size >= LOCKS_TO_END) {
            return finishTurn(game.copy(pendingColor = null), now, phase2Played = false)
        }
        var g = game
        g.pendingColor?.let { p ->
            g = if (p in colorCells(g, active)) {
                g.copy(
                    pendingColor = null,
                    sheets = g.sheets + (active to crossOnSheet(g.sheetOf(active), p.row, p.value, g.layout)),
                    activeCrossed = true
                )
            } else {
                g.copy(pendingColor = null, colorDone = false, colorDeadline = phaseDeadline(g, now))
            }
        }
        if (!g.colorDone) return g
        return finishTurn(g, now, phase2Played = true)
    }

    /**
     * Fin de tour : pénalité (le joueur actif n'a coché ni en phase 1 ni en phase 2, alors qu'il
     * a pu jouer sa phase 2), verrouillages, fin de partie, joueur suivant.
     */
    private fun finishTurn(game: Game, now: Long, phase2Played: Boolean): Game {
        val active = game.currentPlayerId ?: return game
        val events = mutableListOf<String>()
        var sheets = game.sheets
        if (phase2Played && !game.activeCrossed) {
            val s = game.sheetOf(active)
            sheets = sheets + (active to s.copy(penalties = s.penalties + 1))
            events += "${game.nameOf(active)} prend une pénalité."
        }

        val newlyLocked = QwixColor.entries.filter { color ->
            color !in game.lockedRows && game.players.any { sheets[it]?.row(color)?.locked == true }
        }
        newlyLocked.forEach { events += "La ligne ${it.label} est verrouillée !" }
        // Règle maison : quand une ligne se ferme, tous les joueurs qui y ont au moins 5 croix
        // gagnent aussi le cadenas (+1 croix), pas seulement celui qui l'a fermée.
        newlyLocked.forEach { color ->
            game.players.forEach { uid ->
                val s = sheets[uid] ?: ScoreSheet()
                val row = s.row(color)
                if (!row.locked && row.crossed.size >= CROSSES_NEEDED_TO_LOCK) {
                    sheets = sheets + (uid to s.copy(rows = s.rows + (color to row.copy(locked = true))))
                }
            }
        }
        val locked = game.lockedRows + newlyLocked

        val over = locked.size >= LOCKS_TO_END ||
            game.players.any { (sheets[it]?.penalties ?: 0) >= MAX_PENALTIES }

        val base = game.copy(
            sheets = sheets,
            lockedRows = locked,
            phase = TurnPhase.ROLL,
            whiteDone = emptyList(),
            colorDone = false,
            pendingColor = null,
            activeCrossed = false,
            deadline = if (over) 0L else rollDeadline(game, now),
            colorDeadline = 0L
        )
        return if (over) {
            base.copy(status = GameStatus.FINISHED, lastEvent = (events + "Partie terminée !").joinToString(" "))
        } else {
            val next = (game.currentPlayerIndex + 1) % game.players.size
            base.copy(
                currentPlayerIndex = next,
                lastEvent = (events + "Au tour de ${game.nameOf(game.players[next])}.").joinToString(" ")
            )
        }
    }
}
