package io.github.el_ermitanho.lafuerza.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.el_ermitanho.lafuerza.app.R
import io.github.el_ermitanho.lafuerza.app.almacen.Almacenes
import io.github.el_ermitanho.lafuerza.app.ui.AzulNoche
import io.github.el_ermitanho.lafuerza.app.ui.Durazno
import io.github.el_ermitanho.lafuerza.app.ui.DuraznoTenue
import io.github.el_ermitanho.lafuerza.app.ui.MainActivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

class FuerzaWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val almacenes = Almacenes(context)
        val inicial = modeloActual(almacenes)
        provideContent {
            val flujo = remember { modelosCambiantes(almacenes) }
            val modelo by flujo.collectAsState(inicial)
            Contenido(modelo)
        }
    }

    private fun modeloActual(almacenes: Almacenes): ModeloWidget =
        PresentadorWidget.presentar(almacenes.lecturas.leer(), almacenes.ajustes.leer().reinicio)

    /** Se repinta solo cuando el trabajo guarda una medición o cambian los ajustes. */
    private fun modelosCambiantes(almacenes: Almacenes): Flow<ModeloWidget> =
        merge(almacenes.lecturas.cambios(), almacenes.ajustes.cambios()).map { modeloActual(almacenes) }

    private companion object {
        val ALTO_COMPLETO = 90.dp
    }

    @Composable
    private fun Contenido(modelo: ModeloWidget) {
        val context = LocalContext.current
        val completo = LocalSize.current.height >= ALTO_COMPLETO
        Column(
            modifier = GlanceModifier.fillMaxSize()
                .background(ColorProvider(AzulNoche))
                .cornerRadius(16.dp)
                .padding(8.dp)
                .clickable(actionRunCallback<ActualizarAhora>()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (completo) Titulo(context.getString(R.string.widget_titulo))
            Barra(context.getString(R.string.etiqueta_tokens), modelo.tokens.fraccion, modelo.tokens.porcentaje ?: context.getString(R.string.sin_valor))
            Barra(context.getString(R.string.etiqueta_semana), modelo.semana.fraccion, modelo.semana.porcentaje ?: context.getString(R.string.sin_valor))
            if (completo) {
                TextoChico(TextosDelWidget.linea(context, modelo).orEmpty())
                TextoChico(TextosDelWidget.reinicio(context, modelo))
            }
        }
    }

    @Composable
    private fun Titulo(texto: String) {
        Text(
            text = texto,
            style = TextStyle(color = ColorProvider(Durazno), fontSize = 14.sp, fontWeight = FontWeight.Bold),
            modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
        )
    }

    @Composable
    private fun Barra(etiqueta: String, fraccion: Float, porcentaje: String) {
        Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text = etiqueta, modifier = GlanceModifier.width(52.dp), style = estilo(12))
            LinearProgressIndicator(
                progress = fraccion,
                modifier = GlanceModifier.defaultWeight().height(8.dp),
                color = ColorProvider(Durazno),
                backgroundColor = ColorProvider(DuraznoTenue),
            )
            Text(text = porcentaje, modifier = GlanceModifier.width(40.dp), style = estilo(12, FontWeight.Bold))
        }
    }

    @Composable
    private fun TextoChico(texto: String) {
        Text(text = texto, style = estilo(11))
    }

    private fun estilo(tamano: Int, peso: FontWeight = FontWeight.Normal) =
        TextStyle(color = ColorProvider(Durazno), fontSize = tamano.sp, fontWeight = peso)
}
