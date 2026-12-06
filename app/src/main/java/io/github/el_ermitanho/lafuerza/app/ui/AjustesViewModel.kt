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
import io.github.el_ermitanho.lafuerza.app.almacen.EntradaDePresupuesto
import io.github.el_ermitanho.lafuerza.app.almacen.UltimaLectura
import io.github.el_ermitanho.lafuerza.app.almacen.ValidadorDeClave
import io.github.el_ermitanho.lafuerza.app.almacen.ValidadorDePresupuesto
import io.github.el_ermitanho.lafuerza.app.casos.Ajustes
import io.github.el_ermitanho.lafuerza.app.dominio.QueContar
import io.github.el_ermitanho.lafuerza.app.dominio.Reinicio
import io.github.el_ermitanho.lafuerza.app.trabajo.Programador
import io.github.el_ermitanho.lafuerza.app.widget.ModeloWidget
import io.github.el_ermitanho.lafuerza.app.widget.PresentadorWidget
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId

/** Lo que muestra y edita la pantalla. La clave escrita vive aquí solo mientras se teclea. */
data class Formulario(
    val claveEscrita: String,
    val hayClaveGuardada: Boolean,
    val presupuesto: String,
    val dia: DayOfWeek,
    val hora: LocalTime,
    val zona: String,
    val contarEscrituraCache: Boolean,
    val contarLecturaCache: Boolean,
    val ultima: UltimaLectura?,
    @StringRes val mensaje: Int?,
)

class AjustesViewModel(aplicacion: Application) : AndroidViewModel(aplicacion) {
    private val almacenes = Almacenes(aplicacion)

    var formulario by mutableStateOf(formularioInicial())
        private set

    init {
        almacenes.lecturas.cambios()
            .onEach { cambiar { copy(ultima = almacenes.lecturas.leer()) } }
            .launchIn(viewModelScope)
    }

    fun escribirClave(texto: String) = cambiar { copy(claveEscrita = texto, mensaje = null) }
    fun escribirPresupuesto(texto: String) = cambiar { copy(presupuesto = texto, mensaje = null) }
    fun elegirDia(dia: DayOfWeek) = cambiar { copy(dia = dia, mensaje = null) }
    fun elegirHora(hora: LocalTime) = cambiar { copy(hora = hora, mensaje = null) }
    fun escribirZona(texto: String) = cambiar { copy(zona = texto, mensaje = null) }
    fun usarZonaDelTelefono() = cambiar { copy(zona = ZoneId.systemDefault().id, mensaje = null) }
    fun contarEscrituras(valor: Boolean) = cambiar { copy(contarEscrituraCache = valor, mensaje = null) }
    fun contarLecturas(valor: Boolean) = cambiar { copy(contarLecturaCache = valor, mensaje = null) }

    fun guardarClave() {
        val limpia = ValidadorDeClave.limpiar(formulario.claveEscrita)
        if (limpia == null) return avisar(R.string.mensaje_clave_invalida)
        try {
            almacenes.boveda.guardar(limpia)
        } catch (e: IllegalStateException) {
            return avisar(R.string.mensaje_clave_no_guardada)
        }
        cambiar { copy(claveEscrita = "", hayClaveGuardada = true, mensaje = R.string.mensaje_clave_guardada) }
        encolarActualizacion()
    }

    fun borrarClave() {
        almacenes.boveda.borrar()
        cambiar { copy(claveEscrita = "", hayClaveGuardada = false, mensaje = R.string.mensaje_clave_borrada) }
        encolarActualizacion()
    }

    fun guardarAjustes() {
        val ajustes = ajustesEscritos() ?: return
        almacenes.ajustes.guardar(ajustes)
        avisar(R.string.mensaje_ajustes_guardados)
        encolarActualizacion()
    }

    /** Lo último medido, con el reinicio de los ajustes guardados. */
    fun modeloDeLaUltima(): ModeloWidget =
        PresentadorWidget.presentar(formulario.ultima, almacenes.ajustes.leer().reinicio)

    fun actualizarAhora() = Programador.actualizarYa(getApplication())

    private fun ajustesEscritos(): Ajustes? {
        val zona = zonaEscrita() ?: return null.also { avisar(R.string.mensaje_zona_invalida) }
        val presupuesto = when (val entrada = ValidadorDePresupuesto.interpretar(formulario.presupuesto)) {
            EntradaDePresupuesto.Ninguno -> null
            is EntradaDePresupuesto.Valido -> entrada.presupuesto
            EntradaDePresupuesto.Invalido -> return null.also { avisar(R.string.mensaje_presupuesto_invalido) }
        }
        val queContar = QueContar(formulario.contarEscrituraCache, formulario.contarLecturaCache)
        return Ajustes(Reinicio(formulario.dia, formulario.hora, zona), presupuesto, queContar)
    }

    private fun zonaEscrita(): ZoneId? =
        try {
            ZoneId.of(formulario.zona.trim())
        } catch (e: DateTimeException) {
            null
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
        val ajustes = almacenes.ajustes.leer()
        return Formulario(
            claveEscrita = "",
            hayClaveGuardada = almacenes.boveda.hayClave(),
            presupuesto = ajustes.presupuesto?.tokensPorSemana?.toString().orEmpty(),
            dia = ajustes.reinicio.dia,
            hora = ajustes.reinicio.hora,
            zona = ajustes.reinicio.zona.id,
            contarEscrituraCache = ajustes.queContar.escrituraCache,
            contarLecturaCache = ajustes.queContar.lecturaCache,
            ultima = almacenes.lecturas.leer(),
            mensaje = null,
        )
    }
}
