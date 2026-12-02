package com.koodo.webly.apk

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * The key that signs generated site apps. Created once on the phone and kept in Webly's
 * private storage and in explicitly exported backups. Updates to generated apps require
 * the same certificate. This key is separate from the Webly release signing key.
 */
class SigningKey(val privateKey: PrivateKey, val certificate: X509Certificate) {

    companion object {
        private const val PRIVATE_KEY = "signer.pkcs8"
        private const val CERTIFICATE = "signer.cer"

        @Synchronized
        fun loadOrCreate(file: File): SigningKey {
            if (file.exists()) {
                return ZipFile(file).use { zip ->
                    val encodedKey = zip.getInputStream(zip.getEntry(PRIVATE_KEY)).use { it.readBytes() }
                    val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(encodedKey))
                    val cert = zip.getInputStream(zip.getEntry(CERTIFICATE)).use {
                        CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate
                    }
                    SigningKey(key, cert)
                }
            }

            val signer = generate()
            val pending = File.createTempFile("site-signer", ".tmp", file.parentFile)
            try {
                ZipOutputStream(pending.outputStream()).use { zip ->
                    zip.putNextEntry(ZipEntry(PRIVATE_KEY))
                    zip.write(signer.privateKey.encoded)
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry(CERTIFICATE))
                    zip.write(signer.certificate.encoded)
                    zip.closeEntry()
                }
                Files.move(pending.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } finally {
                pending.delete()
            }
            return signer
        }

        fun generate(): SigningKey {
            val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, SecureRandom()) }.generateKeyPair()
            val cert = selfSignedCertificate(kp.public.encoded, kp.private, "Webly Apps")
            return SigningKey(kp.private, cert)
        }

        /** Minimal X.509 v3 certificate, DER-encoded by hand (Android has no public cert builder). */
        fun selfSignedCertificate(publicKeyInfo: ByteArray, key: PrivateKey, commonName: String): X509Certificate {
            val sha256WithRsa = Der.seq(Der.oid("1.2.840.113549.1.1.11"), Der.NULL)
            val name = Der.seq(Der.set(Der.seq(Der.oid("2.5.4.3"), Der.utf8(commonName))))
            val now = System.currentTimeMillis()
            val validity = Der.seq(
                Der.utcTime(Date(now - 86_400_000L)),
                Der.generalizedTime(Date(now + 100L * 365 * 86_400_000L)),
            )
            val serial = BigInteger(63, SecureRandom()).add(BigInteger.ONE)
            val tbs = Der.seq(
                Der.explicit(0, Der.integer(BigInteger.valueOf(2))),
                Der.integer(serial),
                sha256WithRsa,
                name,
                validity,
                name,
                publicKeyInfo,
            )
            val sig = Signature.getInstance("SHA256withRSA").run { initSign(key); update(tbs); sign() }
            val der = Der.seq(tbs, sha256WithRsa, Der.bitString(sig))
            return CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(der)) as X509Certificate
        }
    }
}

/** Tiny DER encoder, just enough for a certificate. */
internal object Der {
    val NULL = byteArrayOf(0x05, 0x00)

    fun tlv(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val n = content.size
        when {
            n < 0x80 -> out.write(n)
            n < 0x100 -> { out.write(0x81); out.write(n) }
            n < 0x10000 -> { out.write(0x82); out.write(n shr 8); out.write(n and 0xFF) }
            else -> { out.write(0x83); out.write(n shr 16); out.write((n shr 8) and 0xFF); out.write(n and 0xFF) }
        }
        out.write(content)
        return out.toByteArray()
    }

    fun seq(vararg parts: ByteArray) = tlv(0x30, parts.fold(ByteArray(0)) { a, b -> a + b })
    fun set(vararg parts: ByteArray) = tlv(0x31, parts.fold(ByteArray(0)) { a, b -> a + b })
    fun integer(v: BigInteger) = tlv(0x02, v.toByteArray())
    fun utf8(s: String) = tlv(0x0C, s.toByteArray(Charsets.UTF_8))
    fun bitString(b: ByteArray) = tlv(0x03, byteArrayOf(0) + b)
    fun explicit(n: Int, content: ByteArray) = tlv(0xA0 or n, content)

    fun oid(dotted: String): ByteArray {
        val arcs = dotted.split('.').map { it.toLong() }
        val out = ByteArrayOutputStream()
        out.write((arcs[0] * 40 + arcs[1]).toInt())
        for (arc in arcs.drop(2)) {
            val stack = ArrayList<Int>()
            var v = arc
            stack.add((v and 0x7F).toInt())
            v = v shr 7
            while (v > 0) { stack.add(((v and 0x7F) or 0x80).toInt()); v = v shr 7 }
            stack.reversed().forEach { out.write(it) }
        }
        return tlv(0x06, out.toByteArray())
    }

    private fun time(pattern: String, d: Date) =
        SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(d).toByteArray(Charsets.US_ASCII)

    fun utcTime(d: Date) = tlv(0x17, time("yyMMddHHmmss'Z'", d))
    fun generalizedTime(d: Date) = tlv(0x18, time("yyyyMMddHHmmss'Z'", d))
}
