package io.github.el_ermitanho.lafuerza.app.widget

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import io.github.el_ermitanho.lafuerza.app.almacen.Almacenes
import io.github.el_ermitanho.lafuerza.app.ui.AzulNoche
import io.github.el_ermitanho.lafuerza.app.ui.Crema
import io.github.el_ermitanho.lafuerza.app.ui.Durazno
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId

/** Velocímetro: la aguja marca la semana usada; la raya del borde, el tiempo transcurrido de la semana. */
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

    /** Se calcula con la hora de este momento: el tiempo avanza aunque no haya lectura nueva. */
    private fun modeloActual(almacenes: Almacenes): ModeloWidget =
        PresentadorWidget.presentar(almacenes.lecturas.leer(), Instant.now())

    /** Se repinta cuando el trabajo guarda una lectura (cada 15 min o al tocar). */
    private fun modelosCambiantes(almacenes: Almacenes): Flow<ModeloWidget> =
        almacenes.lecturas.cambios().map { modeloActual(almacenes) }

    private companion object {
        val TEXTO = ColorProvider(day = AzulNoche, night = Durazno)
        val FONDO = ColorProvider(day = Crema, night = AzulNoche)
        const val ANCHO_TEXTOS_AL_LADO = 0.5f
    }

    @Composable
    private fun Contenido(modelo: ModeloWidget) {
        val context = LocalContext.current
        val tamano = LocalSize.current
        val disposicion = Disposicion.de(tamano.width.value, tamano.height.value)
        val diametro = disposicion.diametroDp(tamano.width.value, tamano.height.value)
        val zona = ZoneId.systemDefault()
        val raiz = GlanceModifier.fillMaxSize().background(FONDO).cornerRadius(16.dp)
            .padding(Disposicion.RELLENO_DP.dp).clickable(actionRunCallback<ActualizarAhora>())
        when (disposicion) {
            Disposicion.SOLO_MEDIDOR -> Box(modifier = raiz, contentAlignment = Alignment.Center) {
                Medidor(context, modelo, diametro)
            }
            Disposicion.TEXTOS_DEBAJO -> Column(
                modifier = raiz,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Medidor(context, modelo, diametro)
                Lineas(modelo, zona, TextAlign.Center)
            }
            Disposicion.TEXTOS_AL_LADO -> Row(modifier = raiz, verticalAlignment = Alignment.CenterVertically) {
                Medidor(context, modelo, diametro)
                Column(modifier = GlanceModifier.width((tamano.width.value * ANCHO_TEXTOS_AL_LADO).dp).padding(start = 8.dp)) {
                    Lineas(modelo, zona, TextAlign.Start)
                }
            }
        }
    }

    @Composable
    private fun Medidor(context: Context, modelo: ModeloWidget, diametroDp: Float) {
        val densidad = context.resources.displayMetrics.density
        val oscuro = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val lado = Velocimetro.ladoEnPixeles(diametroDp, densidad)
        val bitmap = DibujoDelVelocimetro.dibujar(modelo, lado, Velocimetro.esPequeno(diametroDp), oscuro)
        val numero = Velocimetro.tamanoNumeroSp(diametroDp)
        // El número va debajo del eje, en la abertura inferior del arco.
        Box(modifier = GlanceModifier.size(diametroDp.dp), contentAlignment = Alignment.BottomCenter) {
            Image(
                provider = ImageProvider(bitmap),
                contentDescription = TextosDelWidget.descripcion(modelo),
                modifier = GlanceModifier.size(diametroDp.dp),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(TextosDelWidget.centro(modelo), style = estilo(numero, FontWeight.Bold), maxLines = 1)
                Text(TextosDelWidget.debajoDelNumero(modelo), style = estilo(maxOf(numero * 0.5f, 9f)), maxLines = 1)
            }
        }
    }

    @Composable
    private fun Lineas(modelo: ModeloWidget, zona: ZoneId, alinear: TextAlign) {
        val lineas = listOfNotNull(
            TextosDelWidget.aviso(modelo),
            TextosDelWidget.reinicioYHace(modelo, zona),
            TextosDelWidget.sesion(modelo, zona),
        )
        lineas.forEach { Text(it, style = estilo(11f).copy(textAlign = alinear), maxLines = 1) }
    }

    private fun estilo(tamanoSp: Float, peso: FontWeight = FontWeight.Normal) =
        TextStyle(color = TEXTO, fontSize = tamanoSp.sp, fontWeight = peso)
}
