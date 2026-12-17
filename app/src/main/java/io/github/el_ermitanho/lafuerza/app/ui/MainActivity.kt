package io.github.el_ermitanho.lafuerza.app.ui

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
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.el_ermitanho.lafuerza.app.R
import io.github.el_ermitanho.lafuerza.app.widget.Textos
import java.time.ZoneId

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // La pantalla maneja un token de GitHub: fuera de capturas y de la vista de recientes.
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
        if (f.avisoRevocar) Alerta(stringResource(R.string.aviso_revocar_clave_vieja))
        if (f.repoPublico) Alerta(Textos.AVISO_REPO_PUBLICO)
        Ayuda()
        SeccionDeRepositorio(vm)
        SeccionDeToken(vm)
        f.mensaje?.let { Text(stringResource(it)) }
        Button(onClick = vm::probar, enabled = !f.probando, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (f.probando) R.string.probando else R.string.boton_probar))
        }
        f.resultadoPrueba?.let { Text(it) }
        SeccionDeMedicion(vm)
    }
}

/** Un aviso que no se puede pasar por alto: grande y en el color de error del tema. */
@Composable
private fun Alerta(texto: String) {
    Text(texto, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.error)
}

@Composable
private fun Ayuda() {
    Text(stringResource(R.string.ayuda_titulo), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.ayuda_texto), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun SeccionDeRepositorio(vm: AjustesViewModel) {
    val f = vm.formulario
    Text(stringResource(R.string.seccion_repositorio), style = MaterialTheme.typography.titleMedium)
    Campo(f.dueno, vm::escribirDueno, R.string.campo_dueno)
    Campo(f.repo, vm::escribirRepo, R.string.campo_repo)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Campo(f.rama, vm::escribirRama, R.string.campo_rama, Modifier.weight(1f))
        Campo(f.ruta, vm::escribirRuta, R.string.campo_ruta, Modifier.weight(1f))
    }
    OutlinedButton(onClick = vm::guardarRepositorio, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.boton_guardar_repositorio))
    }
}

@Composable
private fun Campo(valor: String, alCambiar: (String) -> Unit, etiqueta: Int, modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value = valor,
        onValueChange = alCambiar,
        label = { Text(stringResource(etiqueta)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
        modifier = modifier,
    )
}

/** Campo seguro (sin copiar ni cortar, siempre oculto): reemplaza al OutlinedTextField con PasswordVisualTransformation. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeccionDeToken(vm: AjustesViewModel) {
    val f = vm.formulario
    Text(stringResource(R.string.seccion_token), style = MaterialTheme.typography.titleMedium)
    OutlinedSecureTextField(
        state = vm.campoToken,
        label = { Text(stringResource(R.string.campo_token)) },
        textObfuscationMode = TextObfuscationMode.Hidden,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
    if (f.hayTokenGuardado) Text(stringResource(R.string.token_guardado))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = vm::guardarToken) { Text(stringResource(R.string.boton_guardar_token)) }
        OutlinedButton(onClick = vm::borrarToken, enabled = f.hayTokenGuardado) {
            Text(stringResource(R.string.boton_borrar_token))
        }
    }
}

@Composable
private fun SeccionDeMedicion(vm: AjustesViewModel) {
    val modelo = vm.modeloDeLaUltima()
    val zona = ZoneId.systemDefault()
    Text(stringResource(R.string.seccion_ultima), style = MaterialTheme.typography.titleMedium)
    Text(Textos.descripcion(modelo))
    listOfNotNull(
        Textos.estado(modelo),
        Textos.reinicio(modelo, zona),
        Textos.actualizado(modelo),
        Textos.sesion(modelo, zona),
    ).forEach { Text(it) }
    Button(onClick = vm::actualizarAhora, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.boton_actualizar_ahora))
    }
}
