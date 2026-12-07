package io.github.el_ermitanho.lafuerza.app.ui

import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.el_ermitanho.lafuerza.app.R
import io.github.el_ermitanho.lafuerza.app.almacen.Almacenes
import io.github.el_ermitanho.lafuerza.app.almacen.CampoDeOrigen
import io.github.el_ermitanho.lafuerza.app.almacen.OrigenEscrito
import io.github.el_ermitanho.lafuerza.app.almacen.ProblemaDeToken
import io.github.el_ermitanho.lafuerza.app.almacen.TokenEscrito
import io.github.el_ermitanho.lafuerza.app.almacen.UltimaLectura
import io.github.el_ermitanho.lafuerza.app.almacen.ValidadorDeOrigen
import io.github.el_ermitanho.lafuerza.app.almacen.ValidadorDeToken
import io.github.el_ermitanho.lafuerza.app.dominio.OrigenDeDatos
import io.github.el_ermitanho.lafuerza.app.trabajo.Fuentes
import io.github.el_ermitanho.lafuerza.app.trabajo.Programador
import io.github.el_ermitanho.lafuerza.app.widget.ModeloWidget
import io.github.el_ermitanho.lafuerza.app.widget.PresentadorWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/** Lo que muestra y edita la pantalla. El token escrito vive aquí solo mientras se teclea. */
data class Formulario(
    val dueno: String,
    val repo: String,
    val rama: String,
    val ruta: String,
    val tokenEscrito: String,
    val hayTokenGuardado: Boolean,
    val ultima: UltimaLectura?,
    @StringRes val mensaje: Int?,
    val resultadoPrueba: String?,
    val probando: Boolean,
) {
    override fun toString() = "Formulario(dueno=$dueno, repo=$repo, rama=$rama, ruta=$ruta, token=***)"
}

class AjustesViewModel(aplicacion: Application) : AndroidViewModel(aplicacion) {
    private val almacenes = Almacenes(aplicacion)

    var formulario by mutableStateOf(formularioInicial())
        private set

    init {
        almacenes.lecturas.cambios()
            .onEach { cambiar { copy(ultima = almacenes.lecturas.leer()) } }
            .launchIn(viewModelScope)
    }

    fun escribirDueno(texto: String) = cambiar { copy(dueno = texto, mensaje = null) }
    fun escribirRepo(texto: String) = cambiar { copy(repo = texto, mensaje = null) }
    fun escribirRama(texto: String) = cambiar { copy(rama = texto, mensaje = null) }
    fun escribirRuta(texto: String) = cambiar { copy(ruta = texto, mensaje = null) }
    fun escribirToken(texto: String) = cambiar { copy(tokenEscrito = texto, mensaje = null) }

    fun guardarRepositorio() {
        val origen = origenEscrito() ?: return
        almacenes.origen.guardar(origen)
        avisar(R.string.mensaje_repositorio_guardado)
        encolarActualizacion()
    }

    fun guardarToken() {
        val token = tokenEscrito() ?: return
        try {
            almacenes.boveda.guardar(token)
        } catch (e: IllegalStateException) {
            return avisar(R.string.mensaje_token_no_guardado)
        } catch (e: IllegalArgumentException) {
            return avisar(R.string.mensaje_token_caracteres)
        }
        cambiar { copy(tokenEscrito = "", hayTokenGuardado = true, mensaje = R.string.mensaje_token_guardado) }
        encolarActualizacion()
    }

    fun borrarToken() {
        almacenes.boveda.borrar()
        cambiar { copy(tokenEscrito = "", hayTokenGuardado = false, mensaje = R.string.mensaje_token_borrado) }
        encolarActualizacion()
    }

    /** Una lectura con lo escrito en pantalla (o el token guardado si el campo está vacío). No guarda nada. */
    fun probar() {
        if (formulario.probando) return
        val origen = origenEscrito() ?: return
        // null: se usa el token guardado, que se descifra ya en segundo plano.
        val token: String? = when {
            formulario.tokenEscrito.isNotBlank() -> tokenEscrito() ?: return
            formulario.hayTokenGuardado -> null
            else -> return avisar(R.string.mensaje_prueba_sin_token)
        }
        cambiar { copy(probando = true, resultadoPrueba = null, mensaje = null) }
        viewModelScope.launch {
            val texto = withContext(Dispatchers.IO) {
                val uso = Fuentes.github(getApplication(), { origen }, { token ?: almacenes.boveda.leer() }).leer()
                ResultadoDePrueba.texto(uso, Instant.now(), ZoneId.systemDefault())
            }
            cambiar { copy(probando = false, resultadoPrueba = texto) }
        }
    }

    /** Lo último leído, visto con la hora de ahora. */
    fun modeloDeLaUltima(): ModeloWidget = PresentadorWidget.presentar(formulario.ultima, Instant.now())

    fun actualizarAhora() = Programador.actualizarYa(getApplication())

    private fun origenEscrito(): OrigenDeDatos? {
        val f = formulario
        return when (val r = ValidadorDeOrigen.validar(f.dueno, f.repo, f.rama, f.ruta)) {
            is OrigenEscrito.Valido -> r.origen
            is OrigenEscrito.Invalido -> null.also { avisar(mensajeDe(r.campo)) }
        }
    }

    private fun tokenEscrito(): String? = when (val r = ValidadorDeToken.validar(formulario.tokenEscrito)) {
        is TokenEscrito.Valido -> r.token
        is TokenEscrito.Invalido -> null.also { avisar(mensajeDe(r.problema)) }
    }

    @StringRes
    private fun mensajeDe(campo: CampoDeOrigen): Int = when (campo) {
        CampoDeOrigen.DUENO -> R.string.mensaje_dueno_invalido
        CampoDeOrigen.REPO -> R.string.mensaje_repo_invalido
        CampoDeOrigen.RAMA -> R.string.mensaje_rama_invalida
        CampoDeOrigen.RUTA -> R.string.mensaje_ruta_invalida
    }

    @StringRes
    private fun mensajeDe(problema: ProblemaDeToken): Int = when (problema) {
        ProblemaDeToken.VACIO -> R.string.mensaje_token_vacio
        ProblemaDeToken.PREFIJO -> R.string.mensaje_token_prefijo
        ProblemaDeToken.CARACTERES -> R.string.mensaje_token_caracteres
        ProblemaDeToken.LARGO -> R.string.mensaje_token_largo
    }

    private fun encolarActualizacion() {
        Programador.asegurarPeriodico(getApplication())
        Programador.actualizarYa(getApplication())
    }

    private fun avisar(@StringRes mensaje: Int) = cambiar { copy(mensaje = mensaje) }

    private fun cambiar(cambio: Formulario.() -> Formulario) {
        formulario = formulario.cambio()
    }

    private fun formularioInicial(): Formulario {
        val origen = almacenes.origen.leer()
        return Formulario(
            dueno = origen.dueno,
            repo = origen.repo,
            rama = origen.rama,
            ruta = origen.ruta,
            tokenEscrito = "",
            hayTokenGuardado = almacenes.boveda.hayClave(),
            ultima = almacenes.lecturas.leer(),
            mensaje = null,
            resultadoPrueba = null,
            probando = false,
        )
    }
}
