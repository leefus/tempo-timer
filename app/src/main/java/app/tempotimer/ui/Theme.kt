package app.tempotimer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import app.tempotimer.model.Phase

val Indigo = Color(0xFF3949AB)
val IndigoDark = Color(0xFF283593)

/** Background colour for each phase on the run screen. */
fun Phase.color(): Color = when (this) {
    Phase.PREPARE -> Color(0xFF2E7D32)
    Phase.WORK -> Color(0xFFD84315)
    Phase.REST -> Color(0xFF1565C0)
    Phase.REST_BETWEEN_SETS -> Color(0xFF00838F)
    Phase.COOL_DOWN -> Color(0xFF6A1B9A)
    Phase.PAUSE -> Color(0xFF455A64)
    Phase.FINISH -> Color(0xFF311B92)
}

fun Color.darker(amount: Float = 0.25f): Color = lerp(this, Color.Black, amount)

@Composable
fun TempoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Indigo,
            onPrimary = Color.White,
            primaryContainer = IndigoDark,
            onSurface = Color(0xFF1A237E),
        ),
        content = content,
    )
}
