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
import kotlinx.coroutines.flow.merge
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
        PresentadorWidget.presentar(almacenes.lecturas.leer(), Instant.now(), almacenes.avisos.repoPublico())

    /** Se repinta cuando el trabajo guarda una lectura (cada 15 min o al tocar) o cuando «Probar» guarda un aviso. */
    private fun modelosCambiantes(almacenes: Almacenes): Flow<ModeloWidget> =
        merge(almacenes.lecturas.cambios(), almacenes.avisos.cambios()).map { modeloActual(almacenes) }

    private companion object {
        val TEXTO = ColorProvider(day = AzulNoche, night = Durazno)
        val FONDO = ColorProvider(day = Crema, night = AzulNoche)
    }

    @Composable
    private fun Contenido(modelo: ModeloWidget) {
        val context = LocalContext.current
        val ancho = LocalSize.current.width.value
        val alto = LocalSize.current.height.value
        val disposicion = Disposicion.de(ancho, alto)
        val diametro = disposicion.diametroDp(ancho, alto)
        val lineas = Textos.lineas(modelo, ZoneId.systemDefault()).take(disposicion.lineasQueCaben(alto))
        val raiz = GlanceModifier.fillMaxSize().background(FONDO).cornerRadius(16.dp)
            .padding(Disposicion.RELLENO_DP.dp).clickable(actionRunCallback<ActualizarAhora>())
        when (disposicion) {
            Disposicion.SOLO_MEDIDOR -> Box(modifier = raiz, contentAlignment = Alignment.Center) {
                Medidor(context, modelo, diametro, disposicion)
            }
            Disposicion.TEXTOS_DEBAJO -> Column(
                modifier = raiz,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Medidor(context, modelo, diametro, disposicion)
                Lineas(lineas, TextAlign.Center)
            }
            Disposicion.TEXTOS_AL_LADO -> Row(modifier = raiz, verticalAlignment = Alignment.CenterVertically) {
                Medidor(context, modelo, diametro, disposicion)
                val columna = GlanceModifier.width((ancho * (1 - Disposicion.PARTE_DEL_MEDIDOR_AL_LADO)).dp)
                    .padding(start = Disposicion.MARGEN_TEXTOS_AL_LADO_DP.dp)
                Column(modifier = columna) { Lineas(lineas, TextAlign.Start) }
            }
        }
    }

    @Composable
    private fun Medidor(context: Context, modelo: ModeloWidget, diametroDp: Float, disposicion: Disposicion) {
        val densidad = context.resources.displayMetrics.density
        val nocturno = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val lado = Velocimetro.ladoEnPixeles(diametroDp, densidad)
        val fondo = if (nocturno) Fondo.OSCURO else Fondo.CLARO
        val bitmap = DibujoDelVelocimetro.dibujar(modelo, lado, Velocimetro.escala(diametroDp), fondo)
        val centro = Velocimetro.centro(diametroDp)
        // El número va debajo del eje, en la abertura inferior del arco; la segunda línea solo si cabe.
        Box(modifier = GlanceModifier.size(diametroDp.dp), contentAlignment = Alignment.BottomCenter) {
            Image(
                provider = ImageProvider(bitmap),
                contentDescription = Textos.descripcion(modelo),
                modifier = GlanceModifier.size(diametroDp.dp),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Textos.centro(modelo), style = estilo(centro.numeroSp, FontWeight.Bold), maxLines = 1)
                centro.segundaLineaSp?.let {
                    Text(Textos.debajoDelNumero(modelo, disposicion), style = estilo(it), maxLines = 1)
                }
            }
        }
    }

    /** Líneas cortas, ya recortadas a las que caben (lo que dice si el dato está vivo va primero). */
    @Composable
    private fun Lineas(lineas: List<String>, alinear: TextAlign) {
        lineas.forEach { Text(it, style = estilo(Disposicion.TEXTO_SP).copy(textAlign = alinear), maxLines = 1) }
    }

    private fun estilo(tamanoSp: Float, peso: FontWeight = FontWeight.Normal) =
        TextStyle(color = TEXTO, fontSize = tamanoSp.sp, fontWeight = peso)
}
