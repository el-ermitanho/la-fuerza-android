package io.github.el_ermitanho.lafuerza.app.almacen

/** Lo que dejó la 0.1: la clave de administrador de Anthropic cifrada, su llave del Keystore y ajustes que ya no se usan. */
interface RastroDeLaVersionVieja {
    /** true si quedaba la clave cifrada o su llave: quien la usó debe revocarla en Anthropic. */
    fun hayClave(): Boolean

    /** Borra todo lo de la 0.1. No lanza. */
    fun borrar()

    /** true solo si se comprobó que ya no queda nada: ni lo cifrado ni la llave (`containsAlias`). */
    fun quedoBorrado(): Boolean
}

/** La marca que deja la migración, para no repetirla. */
interface MarcaDeMigracion {
    var version: Int

    /** Pendiente de mostrar en la pantalla de ajustes: «revoca la clave de administrador». */
    var avisarRevocar: Boolean
}

/**
 * De la 0.1 (Usage API de Anthropic con clave de administrador) a la 0.2 (uso.json en GitHub). Puro: lo de
 * Android está en [Migracion]. La marca solo se pone cuando se comprobó que la llave vieja ya no está; si el
 * Keystore falló, se reintenta en el próximo arranque.
 */
object Migrador {
    const val VERSION_ACTUAL = 2

    fun migrar(rastro: RastroDeLaVersionVieja, marca: MarcaDeMigracion) {
        if (marca.version >= VERSION_ACTUAL) return
        // Antes de borrar: si se borra y luego falla la comprobación, en el reintento ya no se sabría.
        if (rastro.hayClave()) marca.avisarRevocar = true
        rastro.borrar()
        if (rastro.quedoBorrado()) marca.version = VERSION_ACTUAL
    }

    /** true una sola vez después de migrar desde una 0.1 que tenía clave guardada. */
    fun tomarAvisoDeRevocar(marca: MarcaDeMigracion): Boolean {
        if (!marca.avisarRevocar) return false
        marca.avisarRevocar = false
        return true
    }
}
