package io.github.el_ermitanho.lafuerza.app.dominio

import java.time.Instant

/** Una ventana de límite de la suscripción (semana o sesión de 5 h): cuánto se usó y cuándo reinicia. */
data class VentanaDeUso(val usado: Porcentaje, val reinicia: Instant)

/**
 * Lo que publica el PC en `uso.json` (ver docs/contrato-uso.md).
 * [semana] y [sesion] son null si Claude Code no las mandó.
 */
data class DatoDeUso(
    val semana: VentanaDeUso?,
    val sesion: VentanaDeUso?,
    val actualizado: Instant,
)
