package io.github.el_ermitanho.lafuerza.app.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.el_ermitanho.lafuerza.app.R
import io.github.el_ermitanho.lafuerza.app.almacen.AjustesDeWidgets
import io.github.el_ermitanho.lafuerza.app.almacen.Dato
import io.github.el_ermitanho.lafuerza.app.almacen.Pcs
import io.github.el_ermitanho.lafuerza.app.widget.FuerzaWidgetReceiver
import io.github.el_ermitanho.lafuerza.app.widget.Refresco
import io.github.el_ermitanho.lafuerza.monitor.Distribucion
import io.github.el_ermitanho.lafuerza.monitor.Pc
import io.github.el_ermitanho.arcanos.ui.ArcanosTema
import io.github.el_ermitanho.arcanos.ui.arcanosFamiliasGoogle

private val familias by lazy { arcanosFamiliasGoogle(R.array.arcanos_fuentes_certs) }

/** Al poner un widget: qué PC muestra y, si es pequeño, qué dato. La abre el lanzador, por eso está exportada. */
class ConfigurarWidgetActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (!esNuestro(widget)) return finish()
        val pcs = Pcs(this).todos()
        val ajustes = AjustesDeWidgets(this)
        setContent {
            ArcanosTema(familias = familias) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Opciones(pcs, ajustes.pcDe(widget, pcs)?.id, ajustes.datoDe(widget), ajustes.distribucionDe(widget)) { pc, dato, distribucion ->
                        ajustes.guardar(widget, pc, dato, distribucion)
                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget))
                        Refresco.ahora(this)
                        finish()
                    }
                }
            }
        }
    }

    /** Cualquier app puede abrir esta pantalla: solo se atiende un widget de verdad nuestro. */
    private fun esNuestro(widget: Int): Boolean =
        AppWidgetManager.getInstance(this).getAppWidgetInfo(widget)?.provider ==
            ComponentName(this, FuerzaWidgetReceiver::class.java)

    companion object {
        fun abrir(context: Context, widget: Int): Intent = Intent(context, ConfigurarWidgetActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
    }
}

@Composable
private fun Opciones(
    pcs: List<Pc>, pcInicial: String?, datoInicial: Dato, distribucionInicial: Distribucion,
    alGuardar: (String?, Dato, Distribucion) -> Unit,
) {
    var pc by rememberSaveable { mutableStateOf(pcInicial) }
    var dato by rememberSaveable { mutableStateOf(datoInicial) }
    var distribucion by rememberSaveable { mutableStateOf(distribucionInicial) }
    Column(
        modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.configurar_pc), style = MaterialTheme.typography.titleMedium)
        if (pcs.isEmpty()) Text(stringResource(R.string.configurar_sin_pc))
        pcs.forEach { Opcion(it.nombre, it.id == pc) { pc = it.id } }
        Text(stringResource(R.string.configurar_distribucion), style = MaterialTheme.typography.titleMedium)
        Distribucion.entries.forEach { Opcion(stringResource(it.nombre()), it == distribucion) { distribucion = it } }
        Text(stringResource(R.string.configurar_dato), style = MaterialTheme.typography.titleMedium)
        Dato.entries.forEach { Opcion(stringResource(it.nombre()), it == dato) { dato = it } }
        Button(onClick = { alGuardar(pc, dato, distribucion) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.boton_listo))
        }
    }
}

private fun Dato.nombre(): Int = when (this) {
    Dato.CPU -> R.string.dato_cpu
    Dato.RAM -> R.string.dato_ram
    Dato.RED -> R.string.dato_red
}

private fun Distribucion.nombre(): Int = when (this) {
    Distribucion.AUTOMATICA -> R.string.distribucion_automatica
    Distribucion.HORIZONTAL -> R.string.distribucion_horizontal
    Distribucion.VERTICAL -> R.string.distribucion_vertical
}

@Composable
private fun Opcion(texto: String, elegida: Boolean, alElegir: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().selectable(selected = elegida, role = Role.RadioButton, onClick = alElegir).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = elegida, onClick = null)
        Text(texto)
    }
}
