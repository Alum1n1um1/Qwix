package com.example.qwix.model

/**
 * Statistiques d'un joueur, calculées à partir des parties TERMINÉES auxquelles il a participé
 * jusqu'au bout (un joueur qui a quitté une partie en cours n'en fait plus partie).
 */
data class PlayerStats(
    val gamesPlayed: Int = 0,
    val wins: Int = 0,
    val averageScore: Double = 0.0,
    /** Moyenne des points marqués par ligne (identifiée par la couleur de son cadenas). */
    val averageByColor: Map<QwixColor, Double> = QwixColor.entries.associateWith { 0.0 },
    /** Nombre de joueurs différents affrontés. */
    val opponents: Int = 0
) {
    /** Taux de victoire entre 0 et 1 (0 sans partie jouée). */
    val winRate: Double get() = if (gamesPlayed == 0) 0.0 else wins.toDouble() / gamesPlayed

    companion object {
        /**
         * Calcule les stats de [uid] à partir de [games] (les parties non terminées ou sans lui
         * sont ignorées). En cas d'égalité au meilleur score, tous les ex æquo gagnent.
         */
        fun compute(uid: String, games: List<Game>): PlayerStats {
            val played = games.filter { it.status == GameStatus.FINISHED && uid in it.players }
            if (played.isEmpty()) return PlayerStats()
            val n = played.size.toDouble()
            val wins = played.count { g ->
                val best = g.players.maxOf { QwixRules.score(g.sheetOf(it)) }
                QwixRules.score(g.sheetOf(uid)) == best
            }
            return PlayerStats(
                gamesPlayed = played.size,
                wins = wins,
                averageScore = played.sumOf { QwixRules.score(it.sheetOf(uid)) } / n,
                averageByColor = QwixColor.entries.associateWith { c ->
                    played.sumOf { QwixRules.rowPoints(it.sheetOf(uid).row(c).count) } / n
                },
                opponents = played.flatMap { it.players }.toSet().minus(uid).size
            )
        }
    }
}
