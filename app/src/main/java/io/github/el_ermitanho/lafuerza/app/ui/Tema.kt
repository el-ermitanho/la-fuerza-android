package io.github.el_ermitanho.lafuerza.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val EsquemaDuotono = darkColorScheme(
    primary = Durazno,
    onPrimary = AzulNoche,
    secondary = Durazno,
    onSecondary = AzulNoche,
    background = AzulNoche,
    onBackground = Durazno,
    surface = AzulNoche,
    onSurface = Durazno,
    surfaceVariant = DuraznoTenue,
    onSurfaceVariant = Durazno,
    outline = Durazno,
    error = Durazno,
    onError = AzulNoche,
)

@Composable
fun LaFuerzaTema(contenido: @Composable () -> Unit) {
    MaterialTheme(colorScheme = EsquemaDuotono, content = contenido)
}
