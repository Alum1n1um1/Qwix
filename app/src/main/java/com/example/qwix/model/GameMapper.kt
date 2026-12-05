package com.example.qwix.model

// Conversion Game <-> Map Firestore. Pur Kotlin (pas de dépendance Firebase) pour être testable.
// Attention : Firestore renvoie les nombres en Long, d'où les conversions via Number.

internal fun Game.toMap(): Map<String, Any?> = mapOf(
    "name" to name,
    "hostId" to hostId,
    "status" to status.name,
    "mode" to mode.name,
    "layout" to layout.toMap(),
    "timed" to timed,
    "highlights" to highlights,
    "players" to players,
    "playerNames" to playerNames,
    "createdAt" to createdAt,
    "currentPlayerIndex" to currentPlayerIndex,
    "phase" to phase.name,
    "dice" to mapOf(
        "white1" to dice.white1,
        "white2" to dice.white2,
        "red" to dice.red,
        "yellow" to dice.yellow,
        "green" to dice.green,
        "blue" to dice.blue
    ),
    "deadline" to deadline,
    "colorDeadline" to colorDeadline,
    "whiteDone" to whiteDone,
    "colorDone" to colorDone,
    "pendingColor" to pendingColor?.let { mapOf("row" to it.row.name, "value" to it.value) },
    "activeCrossed" to activeCrossed,
    "lockedRows" to lockedRows.map { it.name },
    "sheets" to sheets.mapValues { it.value.toMap() },
    "lastEvent" to lastEvent
)

internal fun ScoreSheet.toMap(): Map<String, Any> =
    QwixColor.entries.associate { color ->
        val row = row(color)
        color.key to mapOf("crossed" to row.crossed, "locked" to row.locked)
    } + ("penalties" to penalties)

/** `layout.{ligne}.colors` / `layout.{ligne}.values` (Firestore n'accepte pas les listes de listes). */
internal fun SheetLayout.toMap(): Map<String, Any> =
    QwixColor.entries.associate { row ->
        val cells = row(row)
        row.key to mapOf("colors" to cells.map { it.color.key }, "values" to cells.map { it.value })
    }

/** Les parties créées avant les modes de jeu n'ont pas de layout : feuille classique. */
private fun layoutFromMap(data: Any?): SheetLayout {
    val map = data as? Map<*, *> ?: return SheetLayout.NORMAL
    return SheetLayout(QwixColor.entries.associateWith { row ->
        val r = map[row.key] as? Map<*, *>
        val colors = r?.get("colors").asStringList().map { k -> QwixColor.entries.firstOrNull { it.key == k } }
        val values = r?.get("values").asIntList()
        if (values.size != SheetLayout.ROW_SIZE || colors.size != values.size || colors.any { it == null }) {
            SheetLayout.normalRow(row)
        } else {
            colors.zip(values) { c, v -> LayoutCell(c!!, v) }
        }
    })
}

internal fun gameFromMap(id: String, data: Map<String, Any?>): Game {
    val dice = data["dice"] as? Map<*, *> ?: emptyMap<String, Any>()
    val names = (data["playerNames"] as? Map<*, *>).orEmpty()
        .mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }
        .toMap()
    val sheets = (data["sheets"] as? Map<*, *>).orEmpty()
        .mapNotNull { (k, v) -> (k as? String)?.let { it to sheetFromMap(v) } }
        .toMap()
    return Game(
        id = id,
        name = data["name"] as? String ?: "",
        hostId = data["hostId"] as? String ?: "",
        status = data["status"].asEnum(GameStatus.WAITING),
        mode = data["mode"].asEnum(GameMode.NORMAL),
        layout = layoutFromMap(data["layout"]),
        timed = data["timed"] as? Boolean ?: false,
        highlights = data["highlights"] as? Boolean ?: true,
        players = data["players"].asStringList(),
        playerNames = names,
        createdAt = (data["createdAt"] as? Number)?.toLong() ?: 0L,
        currentPlayerIndex = data["currentPlayerIndex"].asInt(),
        phase = data["phase"].asEnum(TurnPhase.ROLL),
        dice = Dice(
            white1 = dice["white1"].asInt(),
            white2 = dice["white2"].asInt(),
            red = dice["red"].asInt(),
            yellow = dice["yellow"].asInt(),
            green = dice["green"].asInt(),
            blue = dice["blue"].asInt()
        ),
        deadline = (data["deadline"] as? Number)?.toLong() ?: 0L,
        colorDeadline = (data["colorDeadline"] as? Number)?.toLong() ?: 0L,
        whiteDone = data["whiteDone"].asStringList(),
        colorDone = data["colorDone"] as? Boolean ?: false,
        pendingColor = (data["pendingColor"] as? Map<*, *>)?.let { p ->
            val row = QwixColor.entries.firstOrNull { it.name == p["row"] }
            val value = p["value"].asInt()
            if (row != null && value in 2..12) Cell(row, value) else null
        },
        activeCrossed = data["activeCrossed"] as? Boolean ?: false,
        lockedRows = data["lockedRows"].asStringList().mapNotNull { s -> QwixColor.entries.firstOrNull { it.name == s } },
        sheets = sheets,
        lastEvent = data["lastEvent"] as? String ?: ""
    )
}

private fun sheetFromMap(data: Any?): ScoreSheet {
    val map = data as? Map<*, *> ?: return ScoreSheet()
    val rows = QwixColor.entries.associateWith { color ->
        val row = map[color.key] as? Map<*, *>
        RowState(
            crossed = row?.get("crossed").asIntList(),
            locked = row?.get("locked") as? Boolean ?: false
        )
    }
    return ScoreSheet(rows = rows, penalties = map["penalties"].asInt())
}

private fun Any?.asInt(default: Int = 0): Int = (this as? Number)?.toInt() ?: default
private fun Any?.asStringList(): List<String> = (this as? List<*>)?.filterIsInstance<String>().orEmpty()
private fun Any?.asIntList(): List<Int> = (this as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty()
private inline fun <reified E : Enum<E>> Any?.asEnum(default: E): E =
    (this as? String)?.let { s -> enumValues<E>().firstOrNull { it.name == s } } ?: default
