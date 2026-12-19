package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.security.keystore.KeyPermanentlyInvalidatedException
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Guarda un único secreto (desde la 0.3, la lista de PC emparejados, que lleva sus claves). */
interface BovedaDeClave {
    /**
     * El secreto, o null si no hay o no se pudo descifrar. Nunca lanza. Solo se borra si ya no se puede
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

/**
 * Secreto cifrado con AES-256-GCM; la llave vive en el Android Keystore y nunca sale de él.
 * Cada bóveda tiene sus propias preferencias y su propio alias de llave.
 */
class BovedaKeystore private constructor(
    context: Context,
    nombrePreferencias: String,
    private val alias: String,
) : BovedaDeClave {
    private val preferencias: SharedPreferences = context.applicationContext
        .getSharedPreferences(nombrePreferencias, Context.MODE_PRIVATE)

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

    /** Si la llave sigue en el Keystore; null si el Keystore no respondió (no se sabe). */
    internal fun tieneLlave(): Boolean? =
        try {
            almacenDeLlaves().containsAlias(alias)
        } catch (e: GeneralSecurityException) {
            null
        } catch (e: IOException) {
            null
        }

    /** Comprobado: no queda nada cifrado y la llave ya no está en el Keystore. */
    internal fun quedoBorrada(): Boolean =
        !preferencias.contains(CAMPO_IV) && !preferencias.contains(CAMPO_CIFRADO) && tieneLlave() == false

    /** Si la llave se perdió, se crea una nueva y se prueba una vez más. Sin datos de la clave en el error. */
    private fun cifrarConReintento(datos: ByteArray): Pair<ByteArray, ByteArray> =
        try {
            cifrar(datos)
        } catch (e: GeneralSecurityException) {
            olvidarLlave()
            try {
                cifrar(datos)
            } catch (e2: GeneralSecurityException) {
                throw IllegalStateException("No se pudo cifrar el secreto")
            }
        }

    private fun cifrar(datos: ByteArray): Pair<ByteArray, ByteArray> {
        val cifrador = Cipher.getInstance(TRANSFORMACION)
        cifrador.init(Cipher.ENCRYPT_MODE, llaveOCrearla())
        return cifrador.iv to cifrador.doFinal(datos)
    }

    private fun descifrar(iv: ByteArray, cifrado: ByteArray): String {
        val cifrador = Cipher.getInstance(TRANSFORMACION)
        cifrador.init(Cipher.DECRYPT_MODE, llaveExistente(), GCMParameterSpec(BITS_DE_ETIQUETA, iv))
        return String(cifrador.doFinal(cifrado), Charsets.UTF_8)
    }

    private fun buscarLlave(): SecretKey? = almacenDeLlaves().getKey(alias, null) as? SecretKey

    private fun llaveExistente(): SecretKey = buscarLlave() ?: throw LlavePerdida()

    private fun llaveOCrearla(): SecretKey = buscarLlave() ?: crearLlave()

    private fun crearLlave(): SecretKey {
        val especificacion = KeyGenParameterSpec.Builder(
            alias,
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
            almacenDeLlaves().deleteEntry(alias)
        } catch (e: GeneralSecurityException) {
            // Sin llave que borrar, o Keystore ocupado: quien necesite saberlo lo comprueba con tieneLlave().
        } catch (e: IOException) {
            // KeyStore.load puede fallar al leer: igual.
        }
    }

    /** commit(): lo borrado tiene que estar fuera del disco antes de seguir (la migración lo comprueba). */
    private fun borrarTodo(): String? {
        preferencias.edit().remove(CAMPO_IV).remove(CAMPO_CIFRADO).commit()
        olvidarLlave()
        return null
    }

    private fun codificar(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun decodificar(texto: String): ByteArray = Base64.decode(texto, Base64.NO_WRAP)

    companion object {
        private const val PROVEEDOR = "AndroidKeyStore"
        private const val TRANSFORMACION = "AES/GCM/NoPadding"
        private const val TAMANO_DE_LLAVE = 256
        private const val BITS_DE_ETIQUETA = 128
        private const val CAMPO_IV = "iv"
        private const val CAMPO_CIFRADO = "cifrado"

        /** Los PC emparejados, con la clave de cada uno. */
        fun deLosPcs(context: Context): BovedaDeClave =
            BovedaKeystore(context, "boveda_pcs", "lafuerza.pcs.v1")

        /** El token de GitHub de la 0.2: solo para borrarlo al migrar. */
        internal fun delToken(context: Context): BovedaKeystore =
            BovedaKeystore(context, "boveda_github", "lafuerza.token_github.v1")

        /** La clave de administrador de Anthropic de la 0.1: solo para borrarla al migrar. */
        internal fun deLaClaveVieja(context: Context): BovedaKeystore =
            BovedaKeystore(context, "boveda", "lafuerza.clave_api.v1")
    }
}
