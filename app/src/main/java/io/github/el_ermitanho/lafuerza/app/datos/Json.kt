package io.github.el_ermitanho.lafuerza.app.datos

/** El texto no es JSON válido o excede los topes. El mensaje nunca incluye el contenido. */
class JsonInvalido(motivo: String) : Exception(motivo)

/**
 * Lector mínimo de JSON en Kotlin puro (org.json no existe en la JVM de pruebas).
 * Devuelve: Map<String, Any?>, List<Any?>, String, Long (enteros que caben), Double, Boolean o null.
 */
object Json {
    const val MAX_PROFUNDIDAD = 32
    const val MAX_CARACTERES = 2_000_000

    fun parsear(texto: String): Any? {
        if (texto.length > MAX_CARACTERES) throw JsonInvalido("documento demasiado grande")
        return AnalizadorJson(texto).leerDocumento()
    }
}

private val NUMERO_JSON = Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")

private class AnalizadorJson(private val texto: String) {
    private var i = 0

    fun leerDocumento(): Any? {
        val v = valor(0)
        saltarBlancos()
        if (i < texto.length) fallar("texto sobrante")
        return v
    }

    private fun fallar(motivo: String): Nothing = throw JsonInvalido("$motivo en $i")

    private fun saltarBlancos() {
        while (i < texto.length && texto[i] in " \t\n\r") i++
    }

    private fun actual(): Char = if (i < texto.length) texto[i] else fallar("fin inesperado")

    private fun exigir(c: Char) {
        if (actual() != c) fallar("se esperaba '$c'")
        i++
    }

    private fun valor(profundidad: Int): Any? {
        if (profundidad > Json.MAX_PROFUNDIDAD) fallar("anidamiento excesivo")
        saltarBlancos()
        return when (actual()) {
            '{' -> objeto(profundidad)
            '[' -> arreglo(profundidad)
            '"' -> cadena()
            't' -> literal("true", true)
            'f' -> literal("false", false)
            'n' -> literal("null", null)
            else -> numero()
        }
    }

    private fun literal(palabra: String, valor: Any?): Any? {
        if (!texto.startsWith(palabra, i)) fallar("literal inválido")
        i += palabra.length
        return valor
    }

    private fun objeto(profundidad: Int): Map<String, Any?> {
        exigir('{')
        val mapa = LinkedHashMap<String, Any?>()
        saltarBlancos()
        if (actual() == '}') { i++; return mapa }
        do {
            saltarBlancos()
            val clave = cadena()
            saltarBlancos()
            exigir(':')
            mapa[clave] = valor(profundidad + 1)
        } while (hayOtroElemento('}'))
        return mapa
    }

    private fun arreglo(profundidad: Int): List<Any?> {
        exigir('[')
        val lista = ArrayList<Any?>()
        saltarBlancos()
        if (actual() == ']') { i++; return lista }
        do {
            lista.add(valor(profundidad + 1))
        } while (hayOtroElemento(']'))
        return lista
    }

    /** Tras un elemento: true si sigue una coma, false si cierra con [cierre]. */
    private fun hayOtroElemento(cierre: Char): Boolean {
        saltarBlancos()
        val c = actual()
        i++
        return when (c) {
            ',' -> true
            cierre -> false
            else -> fallar("se esperaba ',' o '$cierre'")
        }
    }

    private fun numero(): Any {
        val inicio = i
        while (i < texto.length && texto[i] in "+-.eE0123456789") i++
        val token = texto.substring(inicio, i)
        if (!NUMERO_JSON.matches(token)) { i = inicio; fallar("valor inválido") }
        // toLongOrNull da null con «.», «e» o si no cabe en un Long: entonces es Double.
        return token.toLongOrNull() ?: token.toDouble()
    }

    private fun cadena(): String {
        exigir('"')
        val sb = StringBuilder()
        while (true) {
            val c = actual()
            i++
            when {
                c == '"' -> return sb.toString()
                c == '\\' -> sb.append(escape())
                c < ' ' -> fallar("carácter de control")
                else -> sb.append(c)
            }
        }
    }

    private fun escape(): Char {
        val c = actual()
        i++
        return when (c) {
            '"', '\\', '/' -> c
            'b' -> '\b'
            'f' -> '\u000C'
            'n' -> '\n'
            'r' -> '\r'
            't' -> '\t'
            'u' -> unicode()
            else -> fallar("escape inválido")
        }
    }

    private fun unicode(): Char {
        if (i + 4 > texto.length) fallar("unicode truncado")
        val cifras = texto.substring(i, i + 4)
        // toIntOrNull acepta signos («+123», «-001»): se exigen exactamente cuatro cifras hexadecimales.
        if (!cifras.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) fallar("unicode inválido")
        val codigo = cifras.toInt(16)
        i += 4
        return codigo.toChar()
    }
}
