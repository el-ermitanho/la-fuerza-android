package io.github.el_ermitanho.lafuerza.app.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import io.github.el_ermitanho.lafuerza.app.R
import io.github.el_ermitanho.lafuerza.app.widget.FuerzaWidgetReceiver
import io.github.el_ermitanho.lafuerza.app.widget.Refresco
import io.github.el_ermitanho.lafuerza.monitor.Pc
import io.github.el_ermitanho.arcanos.ui.ArcanosTema
import io.github.el_ermitanho.arcanos.ui.arcanosFamiliasGoogle

private val familias by lazy { arcanosFamiliasGoogle(R.array.arcanos_fuentes_certs) }

class MainActivity : ComponentActivity() {
    private val modelo: PantallaViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Aquí se puede pegar un código con la clave de un PC: fuera de capturas y de la vista de recientes.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            ArcanosTema(familias = familias) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Pantalla(modelo)
                }
            }
        }
    }

    /** Al volver (por ejemplo, tocando el widget) se busca el PC otra vez: pudo cambiar de dirección. */
    override fun onRestart() {
        super.onRestart()
        modelo.comprobarTodos()
    }
}

@Composable
private fun Pantalla(vm: PantallaViewModel) {
    val estado = vm.estado
    Column(
        modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
        estado.avisos.forEach { Text(stringResource(it), style = MaterialTheme.typography.titleMedium) }
        estado.mensaje?.let { Text(stringResource(it)) }
        if (estado.pcs.isEmpty()) Text(stringResource(R.string.ayuda_texto))
        estado.pcs.forEach { TarjetaDelPc(it, estado.estados[it.id], vm) }
        SeccionDeEmparejar(vm)
        BotonDelWidget(vm)
        Text(stringResource(R.string.acerca_titulo), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.acerca_texto), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TarjetaDelPc(pc: Pc, estado: EstadoDelPc?, vm: PantallaViewModel) {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(pc.nombre, style = MaterialTheme.typography.titleMedium)
            estado?.let { Text(stringResource(it.texto)) }
            Button(
                onClick = { context.startActivity(PantallaCompletaActivity.abrir(context, pc.id)) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.boton_pantalla_completa)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { vm.comprobar(pc) }, enabled = estado != EstadoDelPc.BUSCANDO) {
                    Text(stringResource(R.string.boton_buscar))
                }
                TextButton(onClick = { vm.quitar(pc) }) { Text(stringResource(R.string.boton_quitar)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeccionDeEmparejar(vm: PantallaViewModel) {
    val escaner = rememberLauncherForActivityResult(ScanContract()) { resultado -> resultado.contents?.let(vm::emparejar) }
    // Sin rememberTextFieldState: guardaría el código, que lleva la clave, en el estado de la pantalla.
    val campo = remember { TextFieldState() }
    val instruccion = stringResource(R.string.escaner_instruccion)
    Button(
        onClick = {
            escaner.launch(
                ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt(instruccion)
                    .setBeepEnabled(false).setOrientationLocked(false),
            )
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.boton_escanear)) }
    OutlinedSecureTextField(
        state = campo,
        label = { Text(stringResource(R.string.campo_codigo)) },
        textObfuscationMode = TextObfuscationMode.Hidden,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedButton(
        onClick = {
            vm.emparejar(campo.text.toString())
            campo.clearText()
        },
        enabled = campo.text.isNotEmpty(),
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.boton_emparejar)) }
}

@Composable
private fun BotonDelWidget(vm: PantallaViewModel) {
    val context = LocalContext.current
    OutlinedButton(
        onClick = { if (!pedirWidget(context)) vm.avisar(R.string.mensaje_widget_a_mano) },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.boton_agregar_widget)) }
    // Android solo deja cambiar un widget ya puesto desde la versión 12; aquí se puede en todas.
    Refresco.widgets(context).forEachIndexed { i, widget ->
        TextButton(onClick = { context.startActivity(ConfigurarWidgetActivity.abrir(context, widget)) }) {
            Text(stringResource(R.string.boton_cambiar_widget, i + 1))
        }
    }
}

/** false si el lanzador no deja agregarlo desde la app. */
private fun pedirWidget(context: Context): Boolean {
    val gestor = AppWidgetManager.getInstance(context)
    return gestor.isRequestPinAppWidgetSupported &&
        gestor.requestPinAppWidget(ComponentName(context, FuerzaWidgetReceiver::class.java), null, null)
}
