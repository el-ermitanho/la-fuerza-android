package io.github.el_ermitanho.lafuerza.app.trabajo

import android.content.Context
import io.github.el_ermitanho.lafuerza.app.almacen.Almacenes
import io.github.el_ermitanho.lafuerza.app.datos.LectorDeUso
import io.github.el_ermitanho.lafuerza.app.datos.TransporteHttps
import io.github.el_ermitanho.lafuerza.app.datos.UsoEnGitHub
import io.github.el_ermitanho.lafuerza.app.datos.VisibilidadEnGitHub
import io.github.el_ermitanho.lafuerza.app.dominio.OrigenDeDatos

/** Arma la fuente real: GitHub, solo HTTPS a api.github.com, tope de 4 KiB. */
object Fuentes {
    private const val VERSION_DESCONOCIDA = "0"

    /** Con el origen y el token guardados. */
    fun github(context: Context, almacenes: Almacenes): UsoEnGitHub =
        github(context, { almacenes.origen.leer() }, { almacenes.boveda.leer() })

    /** Con un origen y un token dados (botón «Probar»). */
    fun github(context: Context, origen: () -> OrigenDeDatos, token: () -> String?): UsoEnGitHub =
        UsoEnGitHub(origen, token, transporte(), versionDeLaApp(context))

    /** Para saber si el repositorio de datos es público: GET sin token a api.github.com. */
    fun visibilidad(context: Context): VisibilidadEnGitHub =
        VisibilidadEnGitHub(TransporteHttps(UsoEnGitHub.HOST, VisibilidadEnGitHub.MAX_CUERPO), versionDeLaApp(context))

    private fun transporte() = TransporteHttps(
        host = UsoEnGitHub.HOST,
        maxCuerpo = LectorDeUso.MAX_BYTES,
        cabecerasDeInteres = UsoEnGitHub.CABECERAS_DE_INTERES,
    )

    @Suppress("DEPRECATION")
    private fun versionDeLaApp(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: VERSION_DESCONOCIDA
}
