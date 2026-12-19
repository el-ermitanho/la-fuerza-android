package io.github.el_ermitanho.lafuerza.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import io.github.el_ermitanho.lafuerza.app.almacen.AjustesDeWidgets
import io.github.el_ermitanho.lafuerza.app.almacen.Historias
import io.github.el_ermitanho.lafuerza.app.almacen.Pcs
import io.github.el_ermitanho.lafuerza.app.red.ClienteDelPc
import io.github.el_ermitanho.lafuerza.app.red.Respuesta
import io.github.el_ermitanho.lafuerza.app.registro.Registro
import io.github.el_ermitanho.lafuerza.monitor.Cadencia
import io.github.el_ermitanho.lafuerza.monitor.Historia
import io.github.el_ermitanho.lafuerza.monitor.Lectura
import io.github.el_ermitanho.lafuerza.monitor.Medida
import io.github.el_ermitanho.lafuerza.monitor.Paso
import io.github.el_ermitanho.lafuerza.monitor.Pc
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Cada paso pregunta una sola vez a cada PC que se esté mostrando, dibuja todos los widgets y pone la siguiente alarma.
 * La alarma no despierta el celular: con la pantalla apagada y en reposo, espera.
 */
object Refresco {
    const val ACCION = "io.github.el_ermitanho.lafuerza.app.REFRESCAR"
    private const val PC_A_LA_VEZ = 4
    private const val MARGEN_DEL_WIDGET_MS = 500L

    private val fondo = Executors.newSingleThreadExecutor()
    private val enCurso = AtomicBoolean(false)

    /** [aviso]: el del receptor, para que Android no cierre el proceso antes de terminar. */
    fun ahora(context: Context, aviso: BroadcastReceiver.PendingResult? = null) {
        val app = context.applicationContext
        // Si el paso anterior sigue esperando a un PC lento, este sobra: aquel pone la siguiente alarma.
        if (!enCurso.compareAndSet(false, true)) {
            aviso?.finish()
            return
        }
        enFondo(aviso) {
            try {
                dar(app)
            } finally {
                enCurso.set(false)
            }
        }
    }

    fun soloPintar(context: Context, aviso: BroadcastReceiver.PendingResult? = null) {
        val app = context.applicationContext
        enFondo(aviso) { pintar(app, Pcs(app).todos()) }
    }

    /**
     * La historia al día, para la pantalla completa. Si un widget ya está midiendo este PC, aprovecha su lectura. Pasa por
     * [fondo], que es el único que escribe la historia. Espera el resultado: no llamar desde el hilo principal.
     */
    fun alDia(context: Context, pc: Pc): List<Lectura> {
        val app = context.applicationContext
        return fondo.submit(Callable {
            val lecturas = Historias(app).leer(pc.id)
            val ahora = SystemClock.elapsedRealtime()
            val ultima = lecturas.lastOrNull()?.enMs?.takeIf { it <= ahora }
            val toca = ultima == null || ahora >= Cadencia.siguiente(ultima, Historia.fallosSeguidos(lecturas)) + MARGEN_DEL_WIDGET_MS
            if (toca) medir(app, pc) else lecturas
        }).get()
    }

    fun detener(context: Context) = alarmas(context).cancel(intento(context))

    private fun enFondo(aviso: BroadcastReceiver.PendingResult?, trabajo: () -> Unit) = fondo.execute {
        try {
            trabajo()
        } catch (e: Exception) { // También ExecutionException, de los hilos que preguntan.
            Registro.error("WIDGET", e)
        } finally {
            aviso?.finish()
        }
    }

    private fun dar(app: Context) {
        val inicio = SystemClock.elapsedRealtime()
        val pantalla = app.getSystemService(PowerManager::class.java).isInteractive
        val paso = Cadencia.decidir(widgets(app).isNotEmpty(), pantalla)
        if (paso == Paso.DETENER) return detener(app)
        // Antes de preguntar: si el proceso muere a medias, la cadena sigue viva.
        programar(app, inicio, fallosSeguidos = 0)
        if (paso == Paso.SOLO_SEGUIR) return
        val pcs = Pcs(app).todos()
        val fallos = medir(app, pcsVisibles(app, pcs))
        pintar(app, pcs)
        if (fallos > 0) programar(app, inicio, fallos)
    }

    /** Devuelve los fallos seguidos del PC que mejor responde: si uno está vivo, se mantiene el ritmo. */
    private fun medir(app: Context, pcs: List<Pc>): Int {
        if (pcs.isEmpty()) return Int.MAX_VALUE
        val hilos = Executors.newFixedThreadPool(PC_A_LA_VEZ)
        try {
            return hilos.invokeAll(pcs.map { Callable { Historia.fallosSeguidos(medir(app, it)) } }).minOf { it.get() }
        } finally {
            hilos.shutdown()
        }
    }

    private fun medir(app: Context, pc: Pc): List<Lectura> {
        val respuesta = ClienteDelPc.preguntar(pc)
        if (respuesta is Respuesta.Medido) Pcs(app).recordarDireccion(pc.id, respuesta.direccion)
        val medida = (respuesta as? Respuesta.Medido)?.medida ?: Medida.NADA
        val historias = Historias(app)
        return Historia.agregar(historias.leer(pc.id), medida, SystemClock.elapsedRealtime())
            .also { historias.guardar(pc.id, it) }
    }

    private fun pcsVisibles(app: Context, pcs: List<Pc>): List<Pc> {
        val ajustes = AjustesDeWidgets(app)
        return widgets(app).toList().mapNotNull { ajustes.pcDe(it, pcs) }.distinctBy { it.id }
    }

    private fun pintar(app: Context, pcs: List<Pc>) {
        val gestor = AppWidgetManager.getInstance(app)
        val ajustes = AjustesDeWidgets(app)
        val historias = Historias(app)
        val ahora = SystemClock.elapsedRealtime()
        for (widget in widgets(app)) {
            val pc = ajustes.pcDe(widget, pcs)
            val modelo = ModeloDelWidget(
                pc?.nombre, pc?.let { historias.leer(it.id) }.orEmpty(), ahora, ajustes.datoDe(widget), ajustes.distribucionDe(widget),
            )
            gestor.updateAppWidget(widget, VistaDelWidget.crear(app, modelo, gestor.getAppWidgetOptions(widget)))
        }
    }

    fun widgets(app: Context): IntArray =
        AppWidgetManager.getInstance(app).getAppWidgetIds(ComponentName(app, FuerzaWidgetReceiver::class.java))

    private fun programar(app: Context, desde: Long, fallosSeguidos: Int) = alarmas(app)
        .set(AlarmManager.ELAPSED_REALTIME, Cadencia.siguiente(desde, fallosSeguidos), intento(app))

    private fun alarmas(context: Context) = context.getSystemService(AlarmManager::class.java)

    private fun intento(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, FuerzaWidgetReceiver::class.java).setAction(ACCION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
