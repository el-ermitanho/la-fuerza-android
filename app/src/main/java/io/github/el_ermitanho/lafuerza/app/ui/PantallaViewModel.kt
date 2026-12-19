package io.github.el_ermitanho.lafuerza.app.ui

import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.el_ermitanho.lafuerza.app.R
import io.github.el_ermitanho.lafuerza.app.almacen.Emparejamiento
import io.github.el_ermitanho.lafuerza.app.almacen.Historias
import io.github.el_ermitanho.lafuerza.app.almacen.LimpiezaDeLaVersionVieja
import io.github.el_ermitanho.lafuerza.app.almacen.Migracion
import io.github.el_ermitanho.lafuerza.app.almacen.MigracionAlMonitor
import io.github.el_ermitanho.lafuerza.app.almacen.Pcs
import io.github.el_ermitanho.lafuerza.app.red.BuscadorDelPc
import io.github.el_ermitanho.lafuerza.app.red.ClienteDelPc
import io.github.el_ermitanho.lafuerza.app.red.Respuesta
import io.github.el_ermitanho.lafuerza.app.widget.Refresco
import io.github.el_ermitanho.lafuerza.monitor.CodigoDeEmparejamiento
import io.github.el_ermitanho.lafuerza.monitor.Pc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class EstadoDelPc(@StringRes val texto: Int) {
    BUSCANDO(R.string.estado_buscando),
    EN_LINEA(R.string.estado_en_linea),
    SIN_CONEXION(R.string.estado_sin_conexion),
    CLAVE_RECHAZADA(R.string.estado_clave_rechazada),
}

data class EstadoDeLaPantalla(
    val pcs: List<Pc> = emptyList(),
    val estados: Map<String, EstadoDelPc> = emptyMap(),
    @StringRes val mensaje: Int? = null,
    val avisos: List<Int> = emptyList(),
)

class PantallaViewModel(aplicacion: Application) : AndroidViewModel(aplicacion) {
    private val pcs = Pcs(aplicacion)

    var estado by mutableStateOf(EstadoDeLaPantalla())
        private set

    init {
        viewModelScope.launch {
            val avisos = withContext(Dispatchers.IO) { migrar() }
            estado = estado.copy(avisos = avisos)
            cargar()
            comprobarTodos()
        }
    }

    /** El código escaneado o pegado. */
    fun emparejar(codigo: String) {
        val pc = CodigoDeEmparejamiento.leer(codigo) ?: return avisar(R.string.mensaje_codigo_invalido)
        viewModelScope.launch {
            val resultado = withContext(Dispatchers.IO) { pcs.emparejar(pc) }
            avisar(
                when (resultado) {
                    Emparejamiento.HECHO -> R.string.mensaje_emparejado
                    Emparejamiento.NO_CABEN_MAS -> R.string.mensaje_no_caben_mas
                    Emparejamiento.ALMACEN_OCUPADO -> R.string.mensaje_almacen_ocupado
                },
            )
            cargar()
            if (resultado == Emparejamiento.HECHO) comprobar(pc)
        }
    }

    /** Pregunta al PC y, si no está donde estaba, lo busca en la red. */
    fun comprobar(pc: Pc) {
        if (estado.estados[pc.id] == EstadoDelPc.BUSCANDO) return
        marcar(pc, EstadoDelPc.BUSCANDO)
        viewModelScope.launch {
            val respuesta = withContext(Dispatchers.IO) {
                ClienteDelPc.preguntar(pc).takeIf { it != Respuesta.SinRespuesta } ?: BuscadorDelPc.buscar(pc)
            }
            if (respuesta is Respuesta.Medido) pcs.recordarDireccion(pc.id, respuesta.direccion)
            marcar(
                pc,
                when (respuesta) {
                    is Respuesta.Medido -> EstadoDelPc.EN_LINEA
                    Respuesta.ClaveRechazada -> EstadoDelPc.CLAVE_RECHAZADA
                    Respuesta.SinRespuesta -> EstadoDelPc.SIN_CONEXION
                },
            )
            Refresco.ahora(getApplication())
        }
    }

    fun quitar(pc: Pc) {
        viewModelScope.launch {
            val quitado = withContext(Dispatchers.IO) {
                pcs.quitar(pc.id).also { if (it) Historias(getApplication()).borrar(pc.id) }
            }
            avisar(if (quitado) R.string.mensaje_quitado else R.string.mensaje_almacen_ocupado)
            cargar()
            Refresco.ahora(getApplication())
        }
    }

    fun avisar(@StringRes mensaje: Int) {
        estado = estado.copy(mensaje = mensaje)
    }

    private suspend fun cargar() {
        val guardados = withContext(Dispatchers.IO) { pcs.todos() }
        estado = estado.copy(pcs = guardados)
    }

    fun comprobarTodos() = estado.pcs.forEach(::comprobar)

    private fun marcar(pc: Pc, suEstado: EstadoDelPc) {
        estado = estado.copy(estados = estado.estados + (pc.id to suEstado))
    }

    /** Normalmente ya lo hizo AlActualizar; aquí se reintenta si el Keystore falló. Devuelve lo que hay que revocar. */
    private fun migrar(): List<Int> {
        val app = getApplication<Application>()
        Migracion.aplicar(app)
        MigracionAlMonitor.aplicar(app)
        LimpiezaDeLaVersionVieja.aplicar(app)
        return listOfNotNull(
            R.string.aviso_revocar_clave_vieja.takeIf { Migracion.tomarAvisoDeRevocar(app) },
            R.string.aviso_revocar_token.takeIf { MigracionAlMonitor.tomarAvisoDeRevocar(app) },
        )
    }
}
