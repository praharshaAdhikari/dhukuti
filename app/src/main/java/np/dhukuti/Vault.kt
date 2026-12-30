package np.dhukuti

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import android.widget.Toast
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.spec.MGF1ParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

/**
 * Bank sign-in passwords, all in one encrypted text. The key that opens it never leaves the phone's secure chip, and the chip
 * uses it once for each fingerprint. Adding a new fingerprint to the phone destroys the key. eSewa is never kept: its PIN also pays.
 */
object Vault {
    private const val KEY = "bank-passwords"
    private const val RSA = "RSA/ECB/OAEPPadding"; private const val AES = "AES/GCM/NoPadding"
    private val OAEP = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)
    private fun keys() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun say(c: Context, s: String) = Toast.makeText(c, s, Toast.LENGTH_LONG).show()

    fun clear() { Store.setVault(null, emptySet()); runCatching { keys().deleteEntry(KEY) } }

    fun save(c: Context, acct: String, password: String, done: () -> Unit) {
        require(acct in CAN_SIGN_IN)
        fun put(old: Map<String, String>) = try { write(old + (acct to password)); Store.setBad(acct, false); done() } catch (x: Exception) { say(c, "Couldn't save it. Add a fingerprint to this phone first.") }
        // Locking needs no fingerprint, so the first password has to ask for one itself.
        if (Store.vault == null) touch(c, "Save $acct password", null) { put(emptyMap()) } else open(c, "Save $acct password", ::put)
    }

    private fun write(all: Map<String, String>) {
        val ks = keys()
        if (Store.vault == null || !ks.containsAlias(KEY)) KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore").apply {
            initialize(KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_DECRYPT).setKeySize(2048).setDigests(KeyProperties.DIGEST_SHA256)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP).setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG).build())
        }.generateKeyPair()
        // Rebuilt outside the chip's store, so that locking needs no fingerprint. Only opening does.
        val pub = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(ks.getCertificate(KEY).publicKey.encoded))
        val once = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val lock = Cipher.getInstance(AES).apply { init(Cipher.ENCRYPT_MODE, once) }
        val text = lock.doFinal(JSONObject(all).toString().toByteArray())
        val key = Cipher.getInstance(RSA).apply { init(Cipher.ENCRYPT_MODE, pub, OAEP) }.doFinal(once.encoded)
        Store.setVault(listOf(key, lock.iv, text).joinToString(".") { Base64.encodeToString(it, Base64.NO_WRAP) }, all.keys)
    }

    /** Asks for one fingerprint, then hands over every saved password. Nothing happens if it is cancelled. */
    fun open(c: Context, title: String, done: (Map<String, String>) -> Unit) {
        val (key, iv, text) = Store.vault!!.split(".").map { Base64.decode(it, Base64.NO_WRAP) }
        val chip = try { Cipher.getInstance(RSA).apply { init(Cipher.DECRYPT_MODE, keys().getKey(KEY, null)!!, OAEP) } }
            catch (x: KeyPermanentlyInvalidatedException) { clear(); return say(c, "This phone's fingerprints changed, so the saved passwords were deleted. Add them again.") }
            catch (x: Exception) { clear(); return say(c, "The saved passwords can't be opened any more, so they were deleted. Add them again.") }
        touch(c, title, chip) {
            val all = try {
                val once = SecretKeySpec(chip.doFinal(key), "AES")
                val o = JSONObject(String(Cipher.getInstance(AES).apply { init(Cipher.DECRYPT_MODE, once, GCMParameterSpec(128, iv)) }.doFinal(text)))
                o.keys().asSequence().associateWith(o::getString)
            } catch (x: Exception) { return@touch say(c, "Couldn't open the saved passwords. Try again.") }
            done(all)
        }
    }

    /** One fingerprint. It also lets [chip] be used once, when there is one. */
    private fun touch(c: Context, title: String, chip: Cipher?, done: () -> Unit) {
        val prompt = BiometricPrompt.Builder(c).setTitle(title).setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).setNegativeButton("Cancel", c.mainExecutor) { _, _ -> }.build()
        val then = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) = done()
            override fun onAuthenticationError(code: Int, s: CharSequence) { if (code != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED && code != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) say(c, s.toString()) }
        }
        if (chip == null) prompt.authenticate(CancellationSignal(), c.mainExecutor, then) else prompt.authenticate(BiometricPrompt.CryptoObject(chip), CancellationSignal(), c.mainExecutor, then)
    }
}
