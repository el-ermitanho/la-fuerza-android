package io.github.el_ermitanho.lafuerza.app.ui

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.el_ermitanho.lafuerza.app.R
import io.github.el_ermitanho.lafuerza.app.almacen.AjustesDeWidgets
import io.github.el_ermitanho.lafuerza.app.almacen.Pcs
import io.github.el_ermitanho.lafuerza.app.widget.DibujoDelWidget
import io.github.el_ermitanho.lafuerza.app.widget.ModeloDelWidget
import io.github.el_ermitanho.lafuerza.app.widget.Refresco
import io.github.el_ermitanho.lafuerza.monitor.Pc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.el_ermitanho.arcanos.ui.ArcanosTema
import io.github.el_ermitanho.arcanos.ui.arcanosFamiliasGoogle

private val familias by lazy { arcanosFamiliasGoogle(R.array.arcanos_fuentes_certs) }

/** El PC a toda la pantalla, para verlo desde lejos. El celular no se apaga mientras está abierta. Al tocar salen los botones. */
class PantallaCompletaActivity : ComponentActivity() {
    private var elegido by mutableStateOf<String?>(null)
    private var pcs by mutableStateOf<List<Pc>>(emptyList())
    private var modelo by mutableStateOf<ModeloDelWidget?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ajustes = AjustesDeWidgets(this)
        orientar(ajustes.pantallaHorizontal)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ocultarBarras()
        elegido = savedInstanceState?.getString(PC) ?: intent.getStringExtra(PC)
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { seguir() } }
        setContent {
            ArcanosTema(familias = familias) {
                Monitor(
                    modelo,
                    alGirar = {
                        ajustes.pantallaHorizontal = !ajustes.pantallaHorizontal
                        orientar(ajustes.pantallaHorizontal)
                    },
                    alCambiarDePc = if (pcs.size > 1) ::siguientePc else null,
                    alCerrar = ::finish,
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(PC, elegido)
    }

    private suspend fun seguir() {
        pcs = withContext(Dispatchers.IO) { Pcs(this@PantallaCompletaActivity).todos() }
        while (true) {
            val pc = pcs.firstOrNull { it.id == elegido } ?: pcs.firstOrNull() ?: return finish()
            val lecturas = withContext(Dispatchers.IO) { Refresco.alDia(this@PantallaCompletaActivity, pc) }
            modelo = ModeloDelWidget(pc.nombre, lecturas, SystemClock.elapsedRealtime())
            delay(PAUSA_MS)
        }
    }

    private fun siguientePc() {
        val actual = pcs.indexOfFirst { it.id == elegido }.coerceAtLeast(0)
        elegido = pcs[(actual + 1) % pcs.size].id
    }

    private fun orientar(horizontal: Boolean) {
        requestedOrientation =
            if (horizontal) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    }

    private fun ocultarBarras() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    companion object {
        private const val PC = "pc"

        /** Mirar la historia es barato; al PC se le sigue preguntando cada 5 s (Refresco.alDia). */
        private const val PAUSA_MS = 1_000L

        fun abrir(context: Context, idDelPc: String): Intent =
            Intent(context, PantallaCompletaActivity::class.java).putExtra(PC, idDelPc)
    }
}

@Composable
private fun Monitor(modelo: ModeloDelWidget?, alGirar: () -> Unit, alCambiarDePc: (() -> Unit)?, alCerrar: () -> Unit) {
    var botones by remember { mutableStateOf(true) }
    LaunchedEffect(botones) {
        if (botones) {
            delay(BOTONES_VISIBLES_MS)
            botones = false
        }
    }
    val descripcion = modelo?.descripcion(LocalConfiguration.current.locales[0]).orEmpty()
    val densidad = LocalDensity.current.density
    val contexto = LocalContext.current
    val dibujo = remember(densidad, contexto) { DibujoDelWidget(densidad, contexto) }
    Box(
        Modifier.fillMaxSize().background(Color(dibujo.superficie))
            .clickable(interactionSource = null, indication = null) { botones = !botones }
            .semantics { contentDescription = descripcion },
    ) {
        Canvas(Modifier.safeDrawingPadding().fillMaxSize()) {
            modelo?.let {
                drawIntoCanvas { lienzo ->
                    dibujo.dibujar(lienzo.nativeCanvas, it, size.width / densidad, size.height / densidad, esquina = 0f)
                }
            }
        }
        if (botones) {
            Row(
                Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(onClick = alGirar) { Text(stringResource(R.string.boton_girar)) }
                alCambiarDePc?.let { Button(onClick = it) { Text(stringResource(R.string.boton_otro_pc)) } }
                Button(onClick = alCerrar) { Text(stringResource(R.string.boton_cerrar)) }
            }
        }
    }
}

private const val BOTONES_VISIBLES_MS = 4_000L
