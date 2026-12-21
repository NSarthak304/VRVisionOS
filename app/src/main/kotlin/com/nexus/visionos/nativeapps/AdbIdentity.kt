package com.nexus.visionos.nativeapps

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val WRAP_ALIAS = "nexus_adb_wrap"

/**
 * The key this phone's Android debugging trusts after pairing. Whoever holds it can get shell access
 * while Wireless debugging is on, so it is stored encrypted with a key that never leaves Android
 * Keystore, in a folder that is never backed up or moved to another phone.
 */
internal class AdbIdentity private constructor(
    private val key: PrivateKey, private val cert: Certificate
) : AbsAdbConnectionManager() {
    init {
        api = Build.VERSION.SDK_INT
        setTimeout(15, TimeUnit.SECONDS)
        isThrowOnUnauthorised = true
    }

    override fun getPrivateKey() = key
    override fun getCertificate() = cert
    override fun getDeviceName() = "Arise VR"

    companion object {
        private fun file(context: Context) = File(context.noBackupFilesDir, "adb-identity")

        private fun wrappingKey(): SecretKey {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey(WRAP_ALIAS, null) as? SecretKey)?.let { return it }
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                init(
                    KeyGenParameterSpec.Builder(WRAP_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .build()
                )
            }.generateKey()
        }

        /** The saved identity, or a new one. Slow the first time; call off the main thread. */
        fun load(context: Context): AdbIdentity = runCatching { read(context) }.getOrNull() ?: create(context)

        private fun read(context: Context): AdbIdentity {
            val data = DataInputStream(ByteArrayInputStream(file(context).readBytes()))
            val iv = ByteArray(data.readInt()).also(data::readFully)
            val sealed = ByteArray(data.readInt()).also(data::readFully)
            val certificate = ByteArray(data.readInt()).also(data::readFully)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, wrappingKey(), GCMParameterSpec(128, iv))
            val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(cipher.doFinal(sealed)))
            val parsed = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(certificate))
            return AdbIdentity(key, parsed)
        }

        private fun create(context: Context): AdbIdentity {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val name = X500Name("CN=Nexus Vision OS")
            val now = System.currentTimeMillis()
            val builder = JcaX509v3CertificateBuilder(
                name, BigInteger.valueOf(now), Date(now - TimeUnit.DAYS.toMillis(1)),
                Date(now + TimeUnit.DAYS.toMillis(365L * 30)), name, pair.public
            )
            val certificate = JcaX509CertificateConverter()
                .getCertificate(builder.build(JcaContentSignerBuilder("SHA256withRSA").build(pair.private)))
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, wrappingKey())
            val sealed = cipher.doFinal(pair.private.encoded)
            file(context).outputStream().use { out ->
                DataOutputStream(out).apply {
                    for (part in listOf(cipher.iv, sealed, certificate.encoded)) {
                        writeInt(part.size)
                        write(part)
                    }
                    flush()
                }
            }
            return AdbIdentity(pair.private, certificate)
        }

        fun delete(context: Context) {
            file(context).delete()
            runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(WRAP_ALIAS) }
        }
    }
}
