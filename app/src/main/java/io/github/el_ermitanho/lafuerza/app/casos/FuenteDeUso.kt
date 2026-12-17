package io.github.el_ermitanho.lafuerza.app.casos

import io.github.el_ermitanho.lafuerza.app.dominio.DatoDeUso

/** Por qué no se pudo leer el uso. Nunca lleva el token ni la respuesta cruda. */
enum class Falla {
    /** No hay token guardado. */
    SIN_TOKEN,

    /** Falta el dueño del repositorio de datos. */
    SIN_REPOSITORIO,

    /** 401: el token no existe, venció o fue revocado. */
    TOKEN_RECHAZADO,

    /**
     * GitHub mandó `x-oauth-scopes`: es un token clásico (o de OAuth), que alcanza a todos los repos del usuario.
     * No se usa: solo se aceptan tokens fine-grained de solo lectura.
     */
    TOKEN_CLASICO,

    /** 403: el token no tiene permiso de lectura sobre ese repositorio. */
    SIN_PERMISO,

    /** 404: el repositorio, la rama o la ruta no existen, o el token no alcanza a verlos. */
    NO_ENCONTRADO,

    /** 429, o 403 por límite de peticiones de GitHub. */
    LIMITE_DE_PETICIONES,
    SIN_CONEXION,
    RESPUESTA_INVALIDA,

    /** `uso.json` trae una `version` que esta app no entiende. */
    FORMATO_NO_SOPORTADO,

    /** 5xx. */
    SERVIDOR,
}

/** Respuesta de la fuente de uso. */
sealed interface Uso {
    data class Leido(val dato: DatoDeUso) : Uso
    data class NoLeido(val falla: Falla) : Uso
}

/** De dónde sale el dato. La implementación real lee `uso.json` de un repositorio privado de GitHub. */
fun interface FuenteDeUso {
    /** Bloquea: llamar fuera del hilo principal. */
    fun leer(): Uso
}
