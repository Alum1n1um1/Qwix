package com.example.qwix.model

/** Les 4 lignes de la feuille de score. Rouge/Jaune : 2 → 12, Vert/Bleu : 12 → 2. */
enum class QwixColor(val ascending: Boolean, val label: String) {
    RED(true, "rouge"),
    YELLOW(true, "jaune"),
    GREEN(false, "verte"),
    BLUE(false, "bleue");

    /** Les nombres de la ligne, dans l'ordre de gauche à droite. */
    val numbers: List<Int> get() = if (ascending) (2..12).toList() else (12 downTo 2).toList()

    /** Position (0..10) d'un nombre dans la ligne. */
    fun indexOf(value: Int): Int = if (ascending) value - 2 else 12 - value

    /** Dernier nombre de la ligne : le cocher verrouille la ligne. */
    val lastNumber: Int get() = if (ascending) 12 else 2

    /** Clé utilisée dans Firestore. */
    val key: String get() = name.lowercase()
}

enum class GameStatus { WAITING, PLAYING, FINISHED }

/** Variantes de feuille, choisies à la création de la partie. */
enum class GameMode(val label: String, val description: String) {
    NORMAL("Normal", "Feuille classique."),
    MIXED_COLORS("Couleurs aléatoires", "Les cases de chaque ligne ont des couleurs mélangées, les nombres restent dans l'ordre."),
    MIXED_NUMBERS("Ordre aléatoire", "Chaque ligne garde sa couleur, mais ses nombres sont mélangés."),
    MIXED_ALL("Complètement aléatoire", "Couleurs et nombres mélangés.");

    val mixColors: Boolean get() = this == MIXED_COLORS || this == MIXED_ALL
    val mixNumbers: Boolean get() = this == MIXED_NUMBERS || this == MIXED_ALL
}

/** ROLL : le joueur actif doit lancer. DECIDE : les joueurs cochent ou passent. */
enum class TurnPhase { ROLL, DECIDE }

/** Ce qu'un joueur donné peut faire à l'instant T. */
enum class PlayerStep {
    NONE,        // pas en partie
    WAIT_ROLL,   // attend que le joueur actif lance
    ROLL,        // je suis actif et je dois lancer
    WHITE,       // étape 1 : somme des deux dés blancs (tous les joueurs)
    COLOR,       // étape 2 : dé blanc + dé de couleur (joueur actif uniquement)
    WAIT_OTHERS  // j'ai fini, j'attends les autres
}

/** Position d'une case sur la feuille : la ligne (identifiée par sa couleur de cadenas) et le nombre. */
data class Cell(val row: QwixColor, val value: Int)

/** Une case imprimée sur la feuille : sa couleur (quel dé de couleur peut la cocher) et son nombre. */
data class LayoutCell(val color: QwixColor, val value: Int)

/**
 * Disposition de la feuille, commune à tous les joueurs d'une partie.
 * Chaque ligne est identifiée par la couleur de son cadenas (verrouiller la ligne retire ce dé)
 * et contient 11 cases, de gauche à droite. La dernière case verrouille la ligne.
 */
data class SheetLayout(val rows: Map<QwixColor, List<LayoutCell>> = NORMAL_ROWS) {
    fun row(color: QwixColor): List<LayoutCell> = rows[color] ?: normalRow(color)

    /** Position (0..10) d'un nombre dans la ligne, -1 s'il n'y figure pas. */
    fun indexOf(row: QwixColor, value: Int): Int = row(row).indexOfFirst { it.value == value }

    fun cellAt(row: QwixColor, value: Int): LayoutCell? = row(row).firstOrNull { it.value == value }

    fun isLast(row: QwixColor, value: Int): Boolean = row(row).lastOrNull()?.value == value

    companion object {
        const val ROW_SIZE = 11
        fun normalRow(color: QwixColor): List<LayoutCell> = color.numbers.map { LayoutCell(color, it) }
        private val NORMAL_ROWS = QwixColor.entries.associateWith { normalRow(it) }
        val NORMAL = SheetLayout()
    }
}

data class Dice(
    val white1: Int = 0,
    val white2: Int = 0,
    val red: Int = 0,
    val yellow: Int = 0,
    val green: Int = 0,
    val blue: Int = 0
) {
    /** 0 = dé retiré (ligne verrouillée) ou pas encore lancé. */
    fun of(color: QwixColor): Int = when (color) {
        QwixColor.RED -> red
        QwixColor.YELLOW -> yellow
        QwixColor.GREEN -> green
        QwixColor.BLUE -> blue
    }

    val rolled: Boolean get() = white1 > 0
}

data class RowState(
    val crossed: List<Int> = emptyList(),
    /** true si CE joueur a coché le dernier nombre (et donc le cadenas). */
    val locked: Boolean = false
) {
    /** Le cadenas compte comme une croix supplémentaire. */
    val count: Int get() = crossed.size + if (locked) 1 else 0
}

data class ScoreSheet(
    val rows: Map<QwixColor, RowState> = QwixColor.entries.associateWith { RowState() },
    val penalties: Int = 0
) {
    fun row(color: QwixColor): RowState = rows[color] ?: RowState()
}

/** Document Firestore `games/{id}` : tout l'état partagé d'une partie. */
data class Game(
    val id: String = "",
    val name: String = "",
    val hostId: String = "",
    val status: GameStatus = GameStatus.WAITING,
    val mode: GameMode = GameMode.NORMAL,
    val layout: SheetLayout = SheetLayout.NORMAL,
    /** Partie avec chrono (10 s pour lancer, 30 s par phase). Sans chrono, les échéances restent à 0. */
    val timed: Boolean = false,
    /** Cases jouables mises en surbrillance (désactivable à la création pour corser le jeu). */
    val highlights: Boolean = true,
    /** Ordre de jeu. */
    val players: List<String> = emptyList(),
    val playerNames: Map<String, String> = emptyMap(),
    val createdAt: Long = 0L,
    val currentPlayerIndex: Int = 0,
    val phase: TurnPhase = TurnPhase.ROLL,
    val dice: Dice = Dice(),
    /**
     * Échéance (epoch ms) du choix en cours : en phase ROLL, le lancer du joueur actif ;
     * en phase DECIDE, l'étape "somme blanche" de tous les joueurs. 0 = pas de chrono.
     */
    val deadline: Long = 0L,
    /** Échéance de l'étape "couleur" du joueur actif (0 tant qu'il n'a pas fini l'étape blanche). */
    val colorDeadline: Long = 0L,
    /** Joueurs ayant terminé l'étape "somme blanche" pour le tour en cours. */
    val whiteDone: List<String> = emptyList(),
    /**
     * Choix de phase 2 du joueur actif fait avant la fin de la phase 1 des autres : il n'est
     * appliqué qu'une fois la phase 1 terminée, et abandonné si la partie s'y termine.
     */
    val pendingColor: Cell? = null,
    /** Le joueur actif a terminé l'étape "couleur". */
    val colorDone: Boolean = false,
    /** Le joueur actif a coché au moins une case ce tour (sinon pénalité). */
    val activeCrossed: Boolean = false,
    /** Lignes verrouillées (effectif à partir du tour suivant le verrouillage). */
    val lockedRows: List<QwixColor> = emptyList(),
    val sheets: Map<String, ScoreSheet> = emptyMap(),
    val lastEvent: String = ""
) {
    val currentPlayerId: String? get() = players.getOrNull(currentPlayerIndex)
    fun nameOf(uid: String): String = playerNames[uid] ?: "Joueur"
    fun sheetOf(uid: String): ScoreSheet = sheets[uid] ?: ScoreSheet()
}
