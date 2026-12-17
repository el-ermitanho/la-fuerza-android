package io.github.el_ermitanho.lafuerza.app.ui

import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.el_ermitanho.lafuerza.app.R
import io.github.el_ermitanho.lafuerza.app.almacen.Almacenes
import io.github.el_ermitanho.lafuerza.app.almacen.CampoDeOrigen
import io.github.el_ermitanho.lafuerza.app.almacen.Migracion
import io.github.el_ermitanho.lafuerza.app.almacen.OrigenEscrito
import io.github.el_ermitanho.lafuerza.app.almacen.ProblemaDeToken
import io.github.el_ermitanho.lafuerza.app.almacen.TokenEscrito
import io.github.el_ermitanho.lafuerza.app.almacen.UltimaLectura
import io.github.el_ermitanho.lafuerza.app.almacen.ValidadorDeOrigen
import io.github.el_ermitanho.lafuerza.app.almacen.ValidadorDeToken
import io.github.el_ermitanho.lafuerza.app.datos.Visibilidad
import io.github.el_ermitanho.lafuerza.app.dominio.OrigenDeDatos
import io.github.el_ermitanho.lafuerza.app.trabajo.Fuentes
import io.github.el_ermitanho.lafuerza.app.trabajo.Programador
import io.github.el_ermitanho.lafuerza.app.widget.FuerzaWidget
import io.github.el_ermitanho.lafuerza.app.widget.ModeloWidget
import io.github.el_ermitanho.lafuerza.app.widget.PresentadorWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/** Lo que muestra y edita la pantalla. El token que se teclea vive aparte, en [AjustesViewModel.campoToken]. */
data class Formulario(
    val dueno: String,
    val repo: String,
    val rama: String,
    val ruta: String,
    val hayTokenGuardado: Boolean,
    val ultima: UltimaLectura?,
    @StringRes val mensaje: Int?,
    val resultadoPrueba: String?,
    val probando: Boolean,
    /** «Probar» (o una prueba anterior del repositorio guardado) vio que el repositorio de datos es público. */
    val repoPublico: Boolean,
    /** Se migró desde la 0.1 con una clave de administrador: hay que revocarla en Anthropic. Se muestra una vez. */
    val avisoRevocar: Boolean,
) {
    override fun toString() = "Formulario(dueno=$dueno, repo=$repo, rama=$rama, ruta=$ruta)"
}

class AjustesViewModel(aplicacion: Application) : AndroidViewModel(aplicacion) {
    private val almacenes = Almacenes(aplicacion)

    /** El token mientras se teclea (campo seguro: sin copiar ni cortar). Se vacía al guardarlo. */
    val campoToken = TextFieldState()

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

    fun guardarRepositorio() {
        val origen = when (val r = origenEscrito()) {
            is OrigenEscrito.Valido -> r.origen
            is OrigenEscrito.Invalido -> return avisar(mensajeDe(r.campo))
        }
        if (origen != almacenes.origen.leer()) {
            // Otro repositorio: lo que se sabía de la visibilidad del anterior ya no vale.
            almacenes.avisos.guardarRepoPublico(false)
            cambiar { copy(repoPublico = false) }
        }
        almacenes.origen.guardar(origen)
        avisar(R.string.mensaje_repositorio_guardado)
        encolarActualizacion()
    }

    fun guardarToken() {
        val token = when (val r = tokenEscrito()) {
            is TokenEscrito.Valido -> r.token
            is TokenEscrito.Invalido -> return avisar(mensajeDe(r.problema))
        }
        try {
            almacenes.boveda.guardar(token)
        } catch (e: IllegalStateException) {
            return avisar(R.string.mensaje_token_no_guardado)
        } catch (e: IllegalArgumentException) {
            return avisar(R.string.mensaje_token_caracteres)
        }
        campoToken.clearText()
        cambiar { copy(hayTokenGuardado = true, mensaje = R.string.mensaje_token_guardado) }
        encolarActualizacion()
    }

    fun borrarToken() {
        almacenes.boveda.borrar()
        campoToken.clearText()
        cambiar { copy(hayTokenGuardado = false, mensaje = R.string.mensaje_token_borrado) }
        encolarActualizacion()
    }

    /**
     * Una lectura con lo escrito en pantalla (o el token guardado si el campo está vacío), y una consulta sin
     * token para saber si el repositorio es público. No guarda la lectura; la visibilidad sí, si es el repositorio guardado.
     */
    fun probar() {
        if (formulario.probando) return
        val origen = when (val r = origenEscrito()) {
            is OrigenEscrito.Valido -> r.origen
            is OrigenEscrito.Invalido -> return avisar(mensajeDe(r.campo))
        }
        // null: se usa el token guardado, que se descifra ya en segundo plano.
        val token: String? = when {
            campoToken.text.isNotBlank() -> when (val r = tokenEscrito()) {
                is TokenEscrito.Valido -> r.token
                is TokenEscrito.Invalido -> return avisar(mensajeDe(r.problema))
            }
            formulario.hayTokenGuardado -> null
            else -> return avisar(R.string.mensaje_prueba_sin_token)
        }
        cambiar { copy(probando = true, resultadoPrueba = null, mensaje = null) }
        viewModelScope.launch {
            val app = getApplication<Application>()
            val (uso, visibilidad) = withContext(Dispatchers.IO) {
                val uso = Fuentes.github(app, { origen }, { token ?: almacenes.boveda.leer() }).leer()
                val visibilidad = Fuentes.visibilidad(app).consultar(origen)
                recordarVisibilidad(origen, visibilidad)
                uso to visibilidad
            }
            val texto = ResultadoDePrueba.texto(uso, visibilidad, Instant.now(), ZoneId.systemDefault())
            val publico = visibilidad == Visibilidad.PUBLICO || almacenes.avisos.repoPublico()
            cambiar { copy(probando = false, resultadoPrueba = texto, repoPublico = publico) }
            FuerzaWidget().updateAll(app)
        }
    }

    /** Lo último leído, visto con la hora de ahora. */
    fun modeloDeLaUltima(): ModeloWidget =
        PresentadorWidget.presentar(formulario.ultima, Instant.now(), almacenes.avisos.repoPublico())

    fun actualizarAhora() = Programador.actualizarYa(getApplication())

    /** Solo cuenta para el widget si es el repositorio guardado; «no se sabe» no borra lo que ya se sabía. */
    private fun recordarVisibilidad(origen: OrigenDeDatos, visibilidad: Visibilidad) {
        if (origen != almacenes.origen.leer()) return
        when (visibilidad) {
            Visibilidad.PUBLICO -> almacenes.avisos.guardarRepoPublico(true)
            Visibilidad.NO_PUBLICO -> almacenes.avisos.guardarRepoPublico(false)
            Visibilidad.DESCONOCIDA -> Unit
        }
    }

    /** Consulta: lo escrito en los campos del repositorio, validado. No avisa. */
    private fun origenEscrito(): OrigenEscrito = formulario.let { ValidadorDeOrigen.validar(it.dueno, it.repo, it.rama, it.ruta) }

    /** Consulta: el token del campo, validado. No avisa. */
    private fun tokenEscrito(): TokenEscrito = ValidadorDeToken.validar(campoToken.text.toString())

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
        ProblemaDeToken.CLASICO -> R.string.mensaje_token_clasico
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
            hayTokenGuardado = almacenes.boveda.hayClave(),
            ultima = almacenes.lecturas.leer(),
            mensaje = null,
            resultadoPrueba = null,
            probando = false,
            repoPublico = almacenes.avisos.repoPublico(),
            avisoRevocar = Migracion.tomarAvisoDeRevocar(getApplication()),
        )
    }
}
