package com.example.qwix.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.qwix.model.Cell
import com.example.qwix.model.LayoutCell
import com.example.qwix.model.QwixColor
import com.example.qwix.model.QwixRules
import com.example.qwix.model.RowState
import com.example.qwix.model.ScoreSheet
import com.example.qwix.model.SheetLayout
import com.example.qwix.ui.theme.BothPhasesHighlight
import com.example.qwix.ui.theme.Phase1Highlight
import com.example.qwix.ui.theme.Phase2Highlight
import com.example.qwix.ui.theme.lightColor
import com.example.qwix.ui.theme.mainColor
import com.example.qwix.ui.theme.textColor

/** Comment une case jouable est mise en évidence. */
enum class CellHighlight { NONE, PHASE1, PHASE2, BOTH }

/**
 * Feuille de score Qwixx : 4 lignes de 11 cases + cadenas, puis pénalités et total.
 * [phase1Cells] (somme des dés blancs) et [phase2Cells] (dé blanc + dé de couleur) sont
 * cliquables, avec deux styles de surbrillance différents.
 * [pendingCell] : choix de phase 2 en attente de la fin de la phase 1 (croix estompée).
 */
@Composable
fun ScoreSheetView(
    sheet: ScoreSheet,
    layout: SheetLayout,
    lockedRows: List<QwixColor>,
    onCellClick: (QwixColor, Int) -> Unit,
    modifier: Modifier = Modifier,
    phase1Cells: Set<Cell> = emptySet(),
    phase2Cells: Set<Cell> = emptySet(),
    bothCells: Set<Cell> = emptySet(),
    /** Parties sans surbrillance : toute case non cochée est cliquable (les règles valident le coup). */
    clickAll: Boolean = false,
    pendingCell: Cell? = null
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        QwixColor.entries.forEach { color ->
            SheetRow(
                color = color,
                cells = layout.row(color),
                lastIndex = QwixRules.lastCrossedIndex(sheet, color, layout),
                row = sheet.row(color),
                rowLocked = color in lockedRows,
                phase1Cells = phase1Cells,
                phase2Cells = phase2Cells,
                bothCells = bothCells,
                clickAll = clickAll,
                pendingCell = pendingCell,
                onCellClick = onCellClick
            )
        }
        PenaltiesAndScore(sheet)
    }
}

@Composable
private fun SheetRow(
    color: QwixColor,
    cells: List<LayoutCell>,
    lastIndex: Int,
    row: RowState,
    rowLocked: Boolean,
    phase1Cells: Set<Cell>,
    phase2Cells: Set<Cell>,
    bothCells: Set<Cell>,
    clickAll: Boolean,
    pendingCell: Cell?,
    onCellClick: (QwixColor, Int) -> Unit
) {
    val main = color.mainColor()
    val light = color.lightColor()

    Box(Modifier.fillMaxWidth()) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(main)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        cells.forEachIndexed { index, cell ->
            val n = cell.value
            val pos = Cell(color, n)
            val crossed = n in row.crossed
            // Case sautée ou ligne fermée : plus jouable, on ne l'affiche plus (l'emplacement reste).
            if (!crossed && (index < lastIndex || rowLocked || row.locked)) {
                Box(Modifier.weight(1f).aspectRatio(0.8f))
                return@forEachIndexed
            }
            SheetCell(
                text = n.toString(),
                crossed = crossed,
                pending = pos == pendingCell,
                // Une case jouable dans les deux phases est proposée en phase 1.
                highlight = when (pos) {
                    in bothCells -> CellHighlight.BOTH
                    in phase1Cells -> CellHighlight.PHASE1
                    in phase2Cells -> CellHighlight.PHASE2
                    else -> CellHighlight.NONE
                },
                cellColor = cell.color,
                clickable = clickAll && !crossed,
                onClick = { onCellClick(color, n) },
                modifier = Modifier.weight(1f)
            )
        }
        // Cadenas
        Box(
            modifier = Modifier
                .weight(1f)
                .aspectRatio(0.8f)
                .clip(RoundedCornerShape(50))
                .background(if (row.locked) Color.Black else light.copy(alpha = if (rowLocked) 0.4f else 1f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Lock,
                contentDescription = "Cadenas ${color.label}",
                tint = if (row.locked) light else color.textColor(),
                modifier = Modifier.size(14.dp)
            )
        }
    }
        // Ligne fermée : un trait la barre en plus du cadenas.
        if (rowLocked || row.locked) {
            Canvas(Modifier.matchParentSize()) {
                val y = size.height / 2
                drawLine(Color.Black, Offset(6.dp.toPx(), y), Offset(size.width - 6.dp.toPx(), y), 3.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun SheetCell(
    text: String,
    crossed: Boolean,
    pending: Boolean,
    highlight: CellHighlight,
    cellColor: QwixColor,
    clickable: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(5.dp)
    val background = when (highlight) {
        CellHighlight.PHASE1 -> Phase1Highlight
        CellHighlight.PHASE2 -> Phase2Highlight
        CellHighlight.BOTH -> BothPhasesHighlight
        CellHighlight.NONE -> cellColor.lightColor()
    }
    val textColor = when (highlight) {
        CellHighlight.PHASE2 -> Color.White
        CellHighlight.BOTH -> Color.Black
        else -> cellColor.textColor()
    }
    var cellModifier = modifier
        .aspectRatio(0.8f)
        .clip(shape)
        .background(background)

    if (highlight != CellHighlight.NONE) {
        val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
            initialValue = 0.5f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "pulseAlpha"
        )
        val borderColor = if (highlight == CellHighlight.PHASE2) Color.White else Color.Black
        cellModifier = cellModifier
            .border(2.5.dp, borderColor.copy(alpha = pulse), shape)
            .clickable(onClick = onClick)
    } else if (clickable) {
        cellModifier = cellModifier.clickable(onClick = onClick)
    }

    Box(cellModifier, contentAlignment = Alignment.Center) {
        Text(text, color = textColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        if (crossed || pending) {
            CrossMark(
                color = Color.Black.copy(alpha = if (crossed) 1f else 0.35f),
                strokeWidth = 3.dp,
                modifier = Modifier.fillMaxSize().padding(4.dp)
            )
        }
    }
}

/** Croix dessinée (et non un caractère ✕) : toujours parfaitement centrée dans sa case. */
@Composable
fun CrossMark(color: Color, modifier: Modifier = Modifier, strokeWidth: Dp = 2.5.dp) {
    Canvas(modifier) {
        val w = strokeWidth.toPx()
        val side = minOf(size.width, size.height)
        val left = (size.width - side) / 2
        val top = (size.height - side) / 2
        drawLine(color, Offset(left, top), Offset(left + side, top + side), w, StrokeCap.Round)
        drawLine(color, Offset(left + side, top), Offset(left, top + side), w, StrokeCap.Round)
    }
}

@Composable
private fun PenaltiesAndScore(sheet: ScoreSheet) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("Pénalités", style = MaterialTheme.typography.labelMedium)
        repeat(QwixRules.MAX_PENALTIES) { i ->
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (i < sheet.penalties) {
                    CrossMark(
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.fillMaxSize().padding(5.dp)
                    )
                }
            }
        }
        Box(Modifier.weight(1f))
        Text(
            text = QwixColor.entries.joinToString(" + ") { QwixRules.rowPoints(sheet.row(it).count).toString() } +
                " − ${sheet.penalties * QwixRules.PENALTY_POINTS} = ${QwixRules.score(sheet)}",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

@Preview(widthDp = 380)
@Composable
private fun ScoreSheetPreview() {
    var sheet = ScoreSheet(penalties = 1)
    listOf(2, 4, 5, 7).forEach { sheet = QwixRules.crossOnSheet(sheet, QwixColor.RED, it) }
    listOf(11, 9).forEach { sheet = QwixRules.crossOnSheet(sheet, QwixColor.BLUE, it) }
    MaterialTheme {
        ScoreSheetView(
            sheet = sheet,
            layout = SheetLayout.NORMAL,
            lockedRows = listOf(QwixColor.GREEN),
            phase1Cells = setOf(Cell(QwixColor.RED, 8), Cell(QwixColor.YELLOW, 8)),
            phase2Cells = setOf(Cell(QwixColor.YELLOW, 9), Cell(QwixColor.BLUE, 6)),
            onCellClick = { _, _ -> }
        )
    }
}
