package io.github.el_ermitanho.lafuerza.app.almacen

/** Lo que dejó una versión anterior: su secreto cifrado, la llave del Keystore y ajustes que ya no se usan. */
interface RastroDeLaVersionVieja {
    /** true si quedaba el secreto cifrado o su llave: quien lo usó debe revocarlo donde lo creó. */
    fun hayClave(): Boolean

    /** Borra todo lo de esa versión. No lanza. */
    fun borrar()

    /** true solo si se comprobó que ya no queda nada: ni lo cifrado ni la llave (`containsAlias`). */
    fun quedoBorrado(): Boolean
}

/** La marca que deja la migración, para no repetirla. */
interface MarcaDeMigracion {
    var version: Int

    /** Pendiente de mostrar en la pantalla: «revoca el secreto que usaba la versión anterior». */
    var avisarRevocar: Boolean
}

/**
 * Los pasos de una versión a otra: a la 0.2 (borra la clave de administrador de Anthropic, [Migracion]) y a la 0.3
 * (borra el token de GitHub, [MigracionAlMonitor]). Puro: lo de Android está en esas dos. La marca solo se pone
 * cuando se comprobó que la llave vieja ya no está; si el Keystore falló, se reintenta en el próximo arranque.
 */
object Migrador {
    const val VERSION_ACTUAL = 2
    const val VERSION_DEL_MONITOR = 3

    fun migrar(rastro: RastroDeLaVersionVieja, marca: MarcaDeMigracion, destino: Int = VERSION_ACTUAL) {
        if (marca.version >= destino) return
        // Antes de borrar: si se borra y luego falla la comprobación, en el reintento ya no se sabría.
        if (rastro.hayClave()) marca.avisarRevocar = true
        rastro.borrar()
        if (rastro.quedoBorrado()) marca.version = destino
    }

    /** true una sola vez después de migrar desde una versión que tenía un secreto guardado. */
    fun tomarAvisoDeRevocar(marca: MarcaDeMigracion): Boolean {
        if (!marca.avisarRevocar) return false
        marca.avisarRevocar = false
        return true
    }
}
