package io.github.el_ermitanho.lafuerza.app.ui

import android.app.TimePickerDialog
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.el_ermitanho.lafuerza.app.R
import io.github.el_ermitanho.lafuerza.app.widget.TextosDelWidget
import java.time.DayOfWeek
import java.time.LocalTime

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // La pantalla maneja una clave de administrador: fuera de capturas y de la vista de recientes.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            LaFuerzaTema {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    PantallaDeAjustes(viewModel())
                }
            }
        }
    }
}

@Composable
private fun PantallaDeAjustes(vm: AjustesViewModel) {
    val f = vm.formulario
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
        SeccionDeClave(vm)
        SeccionDeSemana(vm)
        SeccionDeCache(vm)
        Button(onClick = vm::guardarAjustes, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.boton_guardar_ajustes))
        }
        f.mensaje?.let { Text(stringResource(it)) }
        SeccionDeMedicion(vm)
    }
}

@Composable
private fun SeccionDeClave(vm: AjustesViewModel) {
    val f = vm.formulario
    Text(stringResource(R.string.aviso_clave), style = MaterialTheme.typography.bodySmall)
    OutlinedTextField(
        value = f.claveEscrita,
        onValueChange = vm::escribirClave,
        label = { Text(stringResource(R.string.campo_clave)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
    if (f.hayClaveGuardada) Text(stringResource(R.string.clave_guardada))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = vm::guardarClave) { Text(stringResource(R.string.boton_guardar)) }
        OutlinedButton(onClick = vm::borrarClave, enabled = f.hayClaveGuardada) {
            Text(stringResource(R.string.boton_borrar_clave))
        }
    }
}

@Composable
private fun SeccionDeSemana(vm: AjustesViewModel) {
    val f = vm.formulario
    OutlinedTextField(
        value = f.presupuesto,
        onValueChange = vm::escribirPresupuesto,
        label = { Text(stringResource(R.string.campo_presupuesto)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        SelectorDeDia(f.dia, vm::elegirDia)
        SelectorDeHora(f.hora, vm::elegirHora)
    }
    OutlinedTextField(
        value = f.zona,
        onValueChange = vm::escribirZona,
        label = { Text(stringResource(R.string.campo_zona)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedButton(onClick = vm::usarZonaDelTelefono) { Text(stringResource(R.string.boton_zona_del_telefono)) }
}

@Composable
private fun SelectorDeDia(dia: DayOfWeek, alElegir: (DayOfWeek) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { abierto = true }) { Text(TextosDelWidget.nombreLargo(dia)) }
    DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
        DayOfWeek.values().forEach { opcion ->
            DropdownMenuItem(
                text = { Text(TextosDelWidget.nombreLargo(opcion)) },
                onClick = { abierto = false; alElegir(opcion) },
            )
        }
    }
}

@Composable
private fun SelectorDeHora(hora: LocalTime, alElegir: (LocalTime) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(onClick = {
        TimePickerDialog(context, { _, h, m -> alElegir(LocalTime.of(h, m)) }, hora.hour, hora.minute, true).show()
    }) { Text(hora.toString()) }
}

@Composable
private fun SeccionDeCache(vm: AjustesViewModel) {
    val f = vm.formulario
    CasillaConTexto(f.contarEscrituraCache, R.string.contar_escrituras_cache, vm::contarEscrituras)
    CasillaConTexto(f.contarLecturaCache, R.string.contar_lecturas_cache, vm::contarLecturas)
}

@Composable
private fun CasillaConTexto(marcada: Boolean, texto: Int, alCambiar: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = marcada, onCheckedChange = alCambiar)
        Text(stringResource(texto))
    }
}

@Composable
private fun SeccionDeMedicion(vm: AjustesViewModel) {
    val context = LocalContext.current
    val modelo = vm.modeloDeLaUltima()
    Button(onClick = vm::actualizarAhora, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.boton_actualizar_ahora))
    }
    LineaDeMedicion(stringResource(R.string.etiqueta_tokens), modelo.tokens.porcentaje)
    LineaDeMedicion(stringResource(R.string.etiqueta_semana), modelo.semana.porcentaje)
    TextosDelWidget.linea(context, modelo)?.let { Text(it) }
    Text(TextosDelWidget.reinicio(context, modelo))
}

@Composable
private fun LineaDeMedicion(etiqueta: String, porcentaje: String?) {
    Text("$etiqueta: ${porcentaje ?: stringResource(R.string.sin_valor)}")
}
