package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.security.keystore.KeyPermanentlyInvalidatedException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface BovedaDeClave {
    /**
     * La clave, o null si no hay o no se pudo descifrar. Nunca lanza. Solo se borra si ya no se puede
     * recuperar (datos alterados, llave perdida o invalidada); un fallo pasajero del Keystore no la destruye.
     */
    fun leer(): String?

    /** @throws IllegalArgumentException si la clave está vacía o pasa de [ValidadorDeClave.LARGO_MAXIMO]. */
    fun guardar(clave: String)
    fun borrar()
    fun hayClave(): Boolean
}

/** La llave del Keystore ya no existe (se desinstaló o se borró): lo cifrado no se puede recuperar. */
private class LlavePerdida : GeneralSecurityException("Llave perdida")

/** Clave cifrada con AES-256-GCM; la llave vive en el Android Keystore y nunca sale de él. */
class BovedaKeystore(context: Context) : BovedaDeClave {
    private val preferencias: SharedPreferences = context.applicationContext
        .getSharedPreferences(NOMBRE_PREFERENCIAS, Context.MODE_PRIVATE)

    override fun leer(): String? {
        val iv = preferencias.getString(CAMPO_IV, null) ?: return null
        val cifrado = preferencias.getString(CAMPO_CIFRADO, null) ?: return null
        return try {
            descifrar(decodificar(iv), decodificar(cifrado))
        } catch (e: AEADBadTagException) {
            borrarTodo()
        } catch (e: KeyPermanentlyInvalidatedException) {
            borrarTodo()
        } catch (e: LlavePerdida) {
            borrarTodo()
        } catch (e: IllegalArgumentException) {
            borrarTodo() // Base64 dañado: lo guardado no sirve.
        } catch (e: GeneralSecurityException) {
            null // Pasajero: se vuelve a intentar en la siguiente lectura.
        } catch (e: RuntimeException) {
            null
        }
    }

    override fun guardar(clave: String) {
        val limpia = requireNotNull(ValidadorDeClave.limpiar(clave)) { "Clave no válida" }
        val (iv, cifrado) = cifrarConReintento(limpia.toByteArray(Charsets.UTF_8))
        preferencias.edit()
            .putString(CAMPO_IV, codificar(iv))
            .putString(CAMPO_CIFRADO, codificar(cifrado))
            .apply()
    }

    override fun borrar() {
        borrarTodo()
    }

    override fun hayClave(): Boolean =
        preferencias.contains(CAMPO_IV) && preferencias.contains(CAMPO_CIFRADO)

    /** Si la llave se perdió, se crea una nueva y se prueba una vez más. Sin datos de la clave en el error. */
    private fun cifrarConReintento(datos: ByteArray): Pair<ByteArray, ByteArray> =
        try {
            cifrar(datos)
        } catch (e: GeneralSecurityException) {
            olvidarLlave()
            try {
                cifrar(datos)
            } catch (e2: GeneralSecurityException) {
                throw IllegalStateException("No se pudo cifrar la clave")
            }
        }

    private fun cifrar(datos: ByteArray): Pair<ByteArray, ByteArray> {
        val cifrador = Cipher.getInstance(TRANSFORMACION)
        cifrador.init(Cipher.ENCRYPT_MODE, llave())
        return cifrador.iv to cifrador.doFinal(datos)
    }

    private fun descifrar(iv: ByteArray, cifrado: ByteArray): String {
        val cifrador = Cipher.getInstance(TRANSFORMACION)
        cifrador.init(Cipher.DECRYPT_MODE, llave(crearSiFalta = false), GCMParameterSpec(BITS_DE_ETIQUETA, iv))
        return String(cifrador.doFinal(cifrado), Charsets.UTF_8)
    }

    private fun llave(crearSiFalta: Boolean = true): SecretKey {
        val existente = almacenDeLlaves().getKey(ALIAS, null) as? SecretKey
        if (existente != null) return existente
        if (!crearSiFalta) throw LlavePerdida()
        return crearLlave()
    }

    private fun crearLlave(): SecretKey {
        val especificacion = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(TAMANO_DE_LLAVE)
            .setUserAuthenticationRequired(false)
            .setRandomizedEncryptionRequired(true)
            .build()
        val generador = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVEEDOR)
        generador.init(especificacion)
        return generador.generateKey()
    }

    private fun almacenDeLlaves(): KeyStore = KeyStore.getInstance(PROVEEDOR).apply { load(null) }

    private fun olvidarLlave() {
        try {
            almacenDeLlaves().deleteEntry(ALIAS)
        } catch (e: GeneralSecurityException) {
            // Sin llave que borrar: no hay nada más que hacer.
        }
    }

    private fun borrarTodo(): String? {
        preferencias.edit().remove(CAMPO_IV).remove(CAMPO_CIFRADO).apply()
        olvidarLlave()
        return null
    }

    private fun codificar(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun decodificar(texto: String): ByteArray = Base64.decode(texto, Base64.NO_WRAP)

    private companion object {
        const val PROVEEDOR = "AndroidKeyStore"
        const val ALIAS = "lafuerza.clave_api.v1"
        const val TRANSFORMACION = "AES/GCM/NoPadding"
        const val TAMANO_DE_LLAVE = 256
        const val BITS_DE_ETIQUETA = 128
        const val NOMBRE_PREFERENCIAS = "boveda"
        const val CAMPO_IV = "iv"
        const val CAMPO_CIFRADO = "cifrado"
    }
}
