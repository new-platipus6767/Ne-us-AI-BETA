package com.example.data.integrations

import android.util.Base64
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pure Kotlin APK packager & signer supporting:
 * - ZIP entries (including 4-byte aligned STORED entries when needed)
 * - JAR v1 signature (META-INF/MANIFEST.MF, CERT.SF, CERT.RSA)
 * - APK Signature Scheme v2 (APK Sig Block 42, ID 0x7109871a, RSA-2048 SHA-256)
 */
object ApkSignerV2 {

    private const val APK_SIG_BLOCK_MAGIC = "APK Sig Block 42"
    private const val APK_SIGNATURE_SCHEME_V2_BLOCK_ID = 0x7109871a
    private const val SIG_ALG_RSA_PKCS1_V15_SHA256 = 0x0103
    private const val CHUNK_SIZE_BYTES = 1024 * 1024

    data class SigningIdentity(
        val keyPair: KeyPair,
        val certDer: ByteArray
    )

    data class ZipInputEntry(
        val path: String,
        val bytes: ByteArray,
        val storeUncompressed: Boolean = false
    )

    fun loadOrCreateIdentity(keystoreDir: File?): SigningIdentity {
        if (keystoreDir != null) {
            val privFile = File(keystoreDir, "nexus_dev_key.pk8")
            val pubFile = File(keystoreDir, "nexus_dev_pub.der")
            val certFile = File(keystoreDir, "nexus_dev_cert.der")
            if (privFile.exists() && pubFile.exists() && certFile.exists()) {
                val loaded = runCatching {
                    val kf = KeyFactory.getInstance("RSA")
                    val priv = kf.generatePrivate(PKCS8EncodedKeySpec(privFile.readBytes()))
                    val pub = kf.generatePublic(X509EncodedKeySpec(pubFile.readBytes()))
                    val certBytes = certFile.readBytes()
                    CertificateFactory.getInstance("X.509")
                        .generateCertificate(ByteArrayInputStream(certBytes))
                        .verify(pub)
                    SigningIdentity(KeyPair(pub, priv), certBytes)
                }.getOrNull()
                if (loaded != null) return loaded
            }
        }

        val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val keyPair = kpg.generateKeyPair()
        val certDer = buildSelfSignedX509Cert(keyPair)

        if (keystoreDir != null) {
            runCatching {
                keystoreDir.mkdirs()
                File(keystoreDir, "nexus_dev_key.pk8").writeBytes(keyPair.private.encoded)
                File(keystoreDir, "nexus_dev_pub.der").writeBytes(keyPair.public.encoded)
                File(keystoreDir, "nexus_dev_cert.der").writeBytes(certDer)
            }
        }
        return SigningIdentity(keyPair, certDer)
    }

    fun buildSignedApkBytes(
        entries: List<ZipInputEntry>,
        identity: SigningIdentity
    ): ByteArray {
        val v1ZipBytes = buildV1SignedZip(entries, identity)
        return applyV2SignatureBlock(v1ZipBytes, identity)
    }

    fun buildV1SignedZip(
        entries: List<ZipInputEntry>,
        identity: SigningIdentity
    ): ByteArray {
        val sha256 = MessageDigest.getInstance("SHA-256")
        val manifestSections = StringBuilder()
        val sfSections = StringBuilder()

        val manifestHeader = buildString {
            append("Manifest-Version: 1.0\r\n")
            append("Created-By: NEXUS-AI-Packager 2.0\r\n\r\n")
        }

        entries.forEach { entry ->
            val digestB64 = encodeBase64NoWrap(sha256.digest(entry.bytes))
            val sec = "Name: ${entry.path}\r\nSHA-256-Digest: $digestB64\r\n\r\n"
            manifestSections.append(sec)

            val secHashB64 = encodeBase64NoWrap(sha256.digest(sec.toByteArray(Charsets.UTF_8)))
            sfSections.append("Name: ${entry.path}\r\nSHA-256-Digest: $secHashB64\r\n\r\n")
        }

        val manifestBytes = (manifestHeader + manifestSections.toString()).toByteArray(Charsets.UTF_8)
        val manifestDigestB64 = encodeBase64NoWrap(sha256.digest(manifestBytes))
        val sfHeader = buildString {
            append("Signature-Version: 1.0\r\n")
            append("Created-By: NEXUS-AI-Packager 2.0\r\n")
            append("SHA-256-Digest-Manifest: $manifestDigestB64\r\n\r\n")
        }
        val sfBytes = (sfHeader + sfSections.toString()).toByteArray(Charsets.UTF_8)
        val certRsaBytes = buildPkcs7SignedData(sfBytes, identity)

        val baos = ByteArrayOutputStream()
        ZipOutputStream(BufferedOutputStream(baos)).use { zos ->
            entries.forEach { item ->
                val ze = ZipEntry(item.path)
                if (item.storeUncompressed) {
                    ze.method = ZipEntry.STORED
                    ze.size = item.bytes.size.toLong()
                    ze.compressedSize = item.bytes.size.toLong()
                    ze.crc = java.util.zip.CRC32().apply { update(item.bytes) }.value
                }
                zos.putNextEntry(ze)
                zos.write(item.bytes)
                zos.closeEntry()
            }

            fun writeMetaEntry(path: String, bytes: ByteArray) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(bytes)
                zos.closeEntry()
            }
            writeMetaEntry("META-INF/MANIFEST.MF", manifestBytes)
            writeMetaEntry("META-INF/CERT.SF", sfBytes)
            writeMetaEntry("META-INF/CERT.RSA", certRsaBytes)
        }
        return baos.toByteArray()
    }

    private fun applyV2SignatureBlock(zipBytes: ByteArray, identity: SigningIdentity): ByteArray {
        val eocdOffset = findEocdOffset(zipBytes)
            ?: throw IllegalStateException("ZIP EOCD not found")
        val eocdBuf = ByteBuffer.wrap(zipBytes, eocdOffset, zipBytes.size - eocdOffset)
            .slice()
            .order(ByteOrder.LITTLE_ENDIAN)
        val cdSize = eocdBuf.getInt(12).toLong() and 0xFFFFFFFFL
        val cdOffset = eocdBuf.getInt(16).toLong() and 0xFFFFFFFFL
        val cdEnd = (cdOffset + cdSize).toInt()
        require(cdOffset >= 0 && cdEnd == eocdOffset) {
            "Unexpected ZIP layout: cdOffset=$cdOffset cdSize=$cdSize eocdOffset=$eocdOffset"
        }

        val contents = zipBytes.copyOfRange(0, cdOffset.toInt())
        val centralDir = zipBytes.copyOfRange(cdOffset.toInt(), eocdOffset)
        val originalEocd = zipBytes.copyOfRange(eocdOffset, zipBytes.size)

        // Section 4 digest uses EOCD with cdOffset pointing to the APK Signing Block (== original cdOffset)
        val rootDigest = computeApkV2ChunkedSha256(listOf(contents, centralDir, originalEocd))

        val spki = identity.keyPair.public.encoded

        val digestEntry = lengthPrefixed { out ->
            writeIntLe(out, SIG_ALG_RSA_PKCS1_V15_SHA256)
            writeLengthPrefixedBytes(out, rootDigest)
        }
        val digestsSeq = lengthPrefixed { out -> out.write(digestEntry) }
        val certsSeq = lengthPrefixed { out -> writeLengthPrefixedBytes(out, identity.certDer) }
        val additionalAttrs = lengthPrefixed { /* empty */ }

        val signedData = ByteArrayOutputStream().apply {
            write(digestsSeq)
            write(certsSeq)
            write(additionalAttrs)
        }.toByteArray()

        val sigBytes = signSha256WithRsa(signedData, identity.keyPair.private)
        val signatureEntry = lengthPrefixed { out ->
            writeIntLe(out, SIG_ALG_RSA_PKCS1_V15_SHA256)
            writeLengthPrefixedBytes(out, sigBytes)
        }
        val signaturesSeq = lengthPrefixed { out -> out.write(signatureEntry) }

        val signerBytes = ByteArrayOutputStream().apply {
            writeLengthPrefixedBytes(this, signedData)
            write(signaturesSeq)
            writeLengthPrefixedBytes(this, spki)
        }.toByteArray()

        val v2SchemeBlock = lengthPrefixed { out ->
            writeLengthPrefixedBytes(out, signerBytes)
        }

        val pairValueLen = 4L + v2SchemeBlock.size
        val sizeOfBlockExcludingFirst8 = (8L + pairValueLen) + 8L + 16L
        val totalSigningBlockSize = (8L + sizeOfBlockExcludingFirst8).toInt()

        val signingBlock = ByteBuffer.allocate(totalSigningBlockSize).order(ByteOrder.LITTLE_ENDIAN).apply {
            putLong(sizeOfBlockExcludingFirst8)
            putLong(pairValueLen)
            putInt(APK_SIGNATURE_SCHEME_V2_BLOCK_ID)
            put(v2SchemeBlock)
            putLong(sizeOfBlockExcludingFirst8)
            put(APK_SIG_BLOCK_MAGIC.toByteArray(Charsets.US_ASCII))
        }.array()

        val patchedEocd = originalEocd.copyOf()
        ByteBuffer.wrap(patchedEocd).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(16, (cdOffset + totalSigningBlockSize).toInt())

        return ByteArrayOutputStream(zipBytes.size + totalSigningBlockSize).apply {
            write(contents)
            write(signingBlock)
            write(centralDir)
            write(patchedEocd)
        }.toByteArray()
    }

    private fun computeApkV2ChunkedSha256(sections: List<ByteArray>): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        val chunkDigests = ByteArrayOutputStream()
        var totalChunks = 0
        val lenHeader = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN)

        sections.forEach { section ->
            var offset = 0
            while (offset < section.size) {
                val chunkLen = minOf(CHUNK_SIZE_BYTES, section.size - offset)
                lenHeader.clear()
                lenHeader.put(0xa5.toByte())
                lenHeader.putInt(chunkLen)
                md.reset()
                md.update(lenHeader.array(), 0, 5)
                md.update(section, offset, chunkLen)
                chunkDigests.write(md.digest())
                totalChunks++
                offset += chunkLen
            }
        }

        val topHeader = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(0x5a.toByte())
            putInt(totalChunks)
        }
        md.reset()
        md.update(topHeader.array(), 0, 5)
        md.update(chunkDigests.toByteArray())
        return md.digest()
    }

    private fun findEocdOffset(zipBytes: ByteArray): Int? {
        val minOffset = maxOf(0, zipBytes.size - 65_557)
        for (i in zipBytes.size - 22 downTo minOffset) {
            if (zipBytes[i] == 0x50.toByte() &&
                zipBytes[i + 1] == 0x4b.toByte() &&
                zipBytes[i + 2] == 0x05.toByte() &&
                zipBytes[i + 3] == 0x06.toByte()
            ) {
                return i
            }
        }
        return null
    }

    // ---- Minimal ASN.1 DER X.509 & PKCS#7 Builders ----

    private val OID_SHA256_WITH_RSA = intArrayOf(1, 2, 840, 113549, 1, 1, 11)
    private val OID_SHA256 = intArrayOf(2, 16, 840, 1, 101, 3, 4, 2, 1)
    private val OID_COMMON_NAME = intArrayOf(2, 5, 4, 3)
    private val OID_PKCS7_DATA = intArrayOf(1, 2, 840, 113549, 1, 7, 1)
    private val OID_PKCS7_SIGNED_DATA = intArrayOf(1, 2, 840, 113549, 1, 7, 2)

    private fun buildSelfSignedX509Cert(keyPair: KeyPair): ByteArray {
        val sha256WithRsaAlg = derSequence(derOid(OID_SHA256_WITH_RSA) + derNull())
        val cnName = derCommonName("NEXUS AI")
        val validity = derSequence(
            derUtcTime("240101000000Z") + derUtcTime("490101000000Z")
        )
        val tbsCert = derSequence(
            derExplicit(0, derInteger(2)) +   // v3
                derInteger(1) +               // serialNumber
                sha256WithRsaAlg +            // signature
                cnName +                      // issuer
                validity +                    // validity
                cnName +                      // subject
                keyPair.public.encoded        // subjectPublicKeyInfo
        )
        val sig = signSha256WithRsa(tbsCert, keyPair.private)
        return derSequence(
            tbsCert + sha256WithRsaAlg + derBitString(sig)
        )
    }

    private fun buildPkcs7SignedData(sfBytes: ByteArray, identity: SigningIdentity): ByteArray {
        val sha256Alg = derSequence(derOid(OID_SHA256) + derNull())
        val sigAlg = derSequence(derOid(OID_SHA256_WITH_RSA) + derNull())
        val issuerAndSerial = derSequence(derCommonName("NEXUS AI") + derInteger(1))
        val sig = signSha256WithRsa(sfBytes, identity.keyPair.private)

        val signerInfo = derSequence(
            derInteger(1) +
                issuerAndSerial +
                sha256Alg +
                sigAlg +
                derOctetString(sig)
        )

        val signedData = derSequence(
            derInteger(1) +
                derSet(sha256Alg) +
                derSequence(derOid(OID_PKCS7_DATA)) +
                derImplicit(0, identity.certDer) +
                derSet(signerInfo)
        )

        return derSequence(
            derOid(OID_PKCS7_SIGNED_DATA) + derExplicit(0, signedData)
        )
    }

    private fun derCommonName(cn: String): ByteArray {
        val utf8 = cn.toByteArray(Charsets.UTF_8)
        val attrTypeAndValue = derSequence(derOid(OID_COMMON_NAME) + derTag(0x0C, utf8))
        return derSequence(derSet(attrTypeAndValue))
    }

    private fun derOid(arcs: IntArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(arcs[0] * 40 + arcs[1])
        for (i in 2 until arcs.size) {
            var v = arcs[i]
            val stack = IntArray(8)
            var len = 0
            do {
                stack[len++] = v and 0x7F
                v = v ushr 7
            } while (v > 0)
            for (j in len - 1 downTo 0) {
                val b = stack[j] or if (j > 0) 0x80 else 0
                out.write(b)
            }
        }
        return derTag(0x06, out.toByteArray())
    }

    private fun derInteger(value: Int): ByteArray = derTag(0x02, byteArrayOf(value.toByte()))
    private fun derNull(): ByteArray = byteArrayOf(0x05, 0x00)
    private fun derUtcTime(utc: String): ByteArray = derTag(0x17, utc.toByteArray(Charsets.US_ASCII))
    private fun derOctetString(bytes: ByteArray): ByteArray = derTag(0x04, bytes)
    private fun derBitString(bytes: ByteArray): ByteArray = derTag(0x03, byteArrayOf(0x00) + bytes)
    private fun derSequence(content: ByteArray): ByteArray = derTag(0x30, content)
    private fun derSet(content: ByteArray): ByteArray = derTag(0x31, content)
    private fun derExplicit(tagNum: Int, content: ByteArray): ByteArray = derTag(0xA0 or tagNum, content)
    private fun derImplicit(tagNum: Int, content: ByteArray): ByteArray = derTag(0xA0 or tagNum, content)

    private fun derTag(tag: Int, content: ByteArray): ByteArray {
        val len = content.size
        val lenBytes = when {
            len < 128 -> byteArrayOf(len.toByte())
            len <= 0xFF -> byteArrayOf(0x81.toByte(), len.toByte())
            len <= 0xFFFF -> byteArrayOf(0x82.toByte(), (len ushr 8).toByte(), len.toByte())
            else -> byteArrayOf(
                0x83.toByte(),
                (len ushr 16).toByte(),
                (len ushr 8).toByte(),
                len.toByte()
            )
        }
        return byteArrayOf(tag.toByte()) + lenBytes + content
    }

    private fun signSha256WithRsa(data: ByteArray, privateKey: PrivateKey): ByteArray {
        return Signature.getInstance("SHA256withRSA").apply {
            initSign(privateKey)
            update(data)
        }.sign()
    }

    private fun encodeBase64NoWrap(bytes: ByteArray): String {
        return runCatching {
            val encoded: String? = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (!encoded.isNullOrEmpty()) encoded else java.util.Base64.getEncoder().encodeToString(bytes)
        }.getOrElse {
            java.util.Base64.getEncoder().encodeToString(bytes)
        }
    }

    private inline fun lengthPrefixed(block: (ByteArrayOutputStream) -> Unit): ByteArray {
        val inner = ByteArrayOutputStream()
        block(inner)
        val bytes = inner.toByteArray()
        return ByteArrayOutputStream(4 + bytes.size).apply {
            writeIntLe(this, bytes.size)
            write(bytes)
        }.toByteArray()
    }

    private fun writeLengthPrefixedBytes(out: ByteArrayOutputStream, bytes: ByteArray) {
        writeIntLe(out, bytes.size)
        out.write(bytes)
    }

    private fun writeIntLe(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }
}
