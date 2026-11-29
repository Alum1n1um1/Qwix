package com.example.qwix.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.qwix.model.QwixColor

// Couleurs des lignes / dés
val QwixRed = Color(0xFFD32F2F)
val QwixRedLight = Color(0xFFFFCDD2)
val QwixYellow = Color(0xFFF2B705)
val QwixYellowLight = Color(0xFFFFE47A)
val QwixGreen = Color(0xFF2E7D32)
val QwixGreenLight = Color(0xFFC8E6C9)
val QwixBlue = Color(0xFF1565C0)
val QwixBlueLight = Color(0xFFBBDEFB)

fun QwixColor.mainColor(): Color = when (this) {
    QwixColor.RED -> QwixRed
    QwixColor.YELLOW -> QwixYellow
    QwixColor.GREEN -> QwixGreen
    QwixColor.BLUE -> QwixBlue
}

/** Jaune foncé : le jaune vif est illisible en texte sur fond clair. */
val QwixYellowText = Color(0xFF7A5C00)

/** Surbrillance des cases jouables : phase 1 (somme blanche) et phase 2 (blanc + couleur). */
val Phase1Highlight = Color.White
val Phase2Highlight = Color(0xFF212121)
/** Case jouable en phase 1 (dés blancs) ET en phase 2 (blanc + couleur). */
val BothPhasesHighlight = Color(0xFF9E9E9E)

/** Couleur des nombres imprimés sur une case claire de cette couleur. */
fun QwixColor.textColor(): Color = if (this == QwixColor.YELLOW) QwixYellowText else mainColor()

fun QwixColor.lightColor(): Color = when (this) {
    QwixColor.RED -> QwixRedLight
    QwixColor.YELLOW -> QwixYellowLight
    QwixColor.GREEN -> QwixGreenLight
    QwixColor.BLUE -> QwixBlueLight
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF37474F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFD8DC),
    onPrimaryContainer = Color(0xFF102027),
    secondary = QwixBlue,
    tertiary = QwixRed,
    background = Color(0xFFF7F7F2),
    surface = Color(0xFFFFFFFF)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB0BEC5),
    onPrimary = Color(0xFF102027),
    primaryContainer = Color(0xFF37474F),
    onPrimaryContainer = Color(0xFFECEFF1),
    secondary = QwixBlueLight,
    tertiary = QwixRedLight
)

@Composable
fun AppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = content
    )
}
