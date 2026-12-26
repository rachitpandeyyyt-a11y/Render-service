package com.example.util

import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Signature
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.CRC32
import java.util.zip.Deflater

/**
 * Pure-Kotlin APK zipalign writer + self-signed X.509 certificate generator +
 * JAR v1 + APK Signature Scheme v2 block signer (zero external crypto dependencies).
 */
object ApkSignerV2 {
    private const val APK_SIG_BLOCK_MAGIC = "APK Sig Block 42"
    private const val APK_V2_BLOCK_ID = 0x7109871a
    private const val SIG_RSA_PKCS1_V15_SHA256 = 0x0103
    private const val CHUNK_SIZE_BYTES = 1024 * 1024

    data class RawZipEntry(
        val name: String,
        val bytes: ByteArray,
        val stored: Boolean
    )

    data class SigningIdentity(
        val privateKey: PrivateKey,
        val certDer: ByteArray
    )

    fun generateSigningIdentity(commonName: String = "RojKit Web App"): SigningIdentity {
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048)
        val kp: KeyPair = kpg.generateKeyPair()
        val certDer = buildSelfSignedCertDer(kp, commonName.take(48).ifBlank { "Web App" })
        return SigningIdentity(kp.private, certDer)
    }

    /**
     * Builds a 4-byte-aligned APK containing the provided entries plus valid v1 (JAR)
     * and v2 (APK Signature Scheme v2) cryptographic signatures.
     */
    fun buildAlignedAndSignedApk(
        entries: List<RawZipEntry>,
        identity: SigningIdentity
    ): ByteArray {
        val baseEntries = entries.filterNot { it.name.startsWith("META-INF/", ignoreCase = true) }

        // 1. Add JAR v1 signature entries FIRST for clean JarInputStream / Android 7.0+ compatibility
        val v1Entries = buildJarV1SignatureEntries(baseEntries, identity)
        val allEntries = v1Entries + baseEntries

        // 2. Write 4-byte-aligned ZIP (sections: [beforeCd | cd | eocd])
        val (beforeCd, cd, eocd) = buildAlignedZipParts(allEntries)

        // 3. Compute APK Signature Scheme v2 digests over the three ZIP sections
        val cdOffset = beforeCd.size.toLong()
        val eocdForDigest = eocd.copyOf().also {
            ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(16, cdOffset.toInt())
        }
        val contentDigest = computeV2ChunkedSha256(beforeCd, cd, eocdForDigest)
        val v2BlockValue = buildV2BlockValue(contentDigest, identity)
        val apkSigBlock = wrapApkSigBlock(APK_V2_BLOCK_ID, v2BlockValue)

        // 4. Patch EOCD central directory offset to account for inserted APK Sig Block
        val newCdOffset = cdOffset + apkSigBlock.size.toLong()
        val finalEocd = eocd.copyOf().also {
            ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(16, newCdOffset.toInt())
        }

        val out = ByteArrayOutputStream(beforeCd.size + apkSigBlock.size + cd.size + finalEocd.size)
        out.write(beforeCd)
        out.write(apkSigBlock)
        out.write(cd)
        out.write(finalEocd)
        return out.toByteArray()
    }

    private fun buildJarV1SignatureEntries(
        entries: List<RawZipEntry>,
        identity: SigningIdentity
    ): List<RawZipEntry> {
        val md = MessageDigest.getInstance("SHA-256")
        val manifestSb = StringBuilder()
        manifestSb.append("Manifest-Version: 1.0\r\n")
        manifestSb.append("Created-By: 1.0 (Android)\r\n\r\n")

        val entrySectionMap = mutableListOf<Pair<String, String>>()
        for (entry in entries.sortedBy { it.name }) {
            val digestB64 = b64(md.digest(entry.bytes))
            val nameLine = wrapManifestLine("Name: ${entry.name}")
            val sec = "$nameLine\r\nSHA-256-Digest: $digestB64\r\n\r\n"
            manifestSb.append(sec)
            entrySectionMap.add(nameLine to sec)
        }
        val manifestBytes = manifestSb.toString().toByteArray(StandardCharsets.UTF_8)

        val sfSb = StringBuilder()
        sfSb.append("Signature-Version: 1.0\r\n")
        sfSb.append("Created-By: 1.0 (Android)\r\n")
        sfSb.append("SHA-256-Digest-Manifest: ").append(b64(md.digest(manifestBytes))).append("\r\n")
        sfSb.append("X-Android-APK-Signed: 2\r\n\r\n")
        for ((nameLine, sec) in entrySectionMap) {
            val secDigest = b64(md.digest(sec.toByteArray(StandardCharsets.UTF_8)))
            sfSb.append(nameLine).append("\r\nSHA-256-Digest: ").append(secDigest).append("\r\n\r\n")
        }
        val sfBytes = sfSb.toString().toByteArray(StandardCharsets.UTF_8)
        val certRsaBytes = buildPkcs7SignedData(sfBytes, identity)

        return listOf(
            RawZipEntry("META-INF/MANIFEST.MF", manifestBytes, stored = false),
            RawZipEntry("META-INF/CERT.SF", sfBytes, stored = false),
            RawZipEntry("META-INF/CERT.RSA", certRsaBytes, stored = false)
        )
    }

    private fun wrapManifestLine(line: String): String {
        val bytes = line.toByteArray(StandardCharsets.UTF_8)
        if (bytes.size <= 72) return line
        val out = StringBuilder(line.length + 16)
        var lineBytes = 0
        var i = 0
        while (i < line.length) {
            val cp = line.codePointAt(i)
            val charStr = String(Character.toChars(cp))
            val cpBytes = charStr.toByteArray(StandardCharsets.UTF_8).size
            val limit = if (out.isEmpty()) 72 else 71
            if (lineBytes + cpBytes > limit && out.isNotEmpty()) {
                out.append("\r\n ")
                lineBytes = 0
            }
            out.append(charStr)
            lineBytes += cpBytes
            i += Character.charCount(cp)
        }
        return out.toString()
    }

    private fun buildAlignedZipParts(entries: List<RawZipEntry>): Triple<ByteArray, ByteArray, ByteArray> {
        val localOut = ByteArrayOutputStream()
        val cdOut = ByteArrayOutputStream()

        for (entry in entries) {
            val nameBytes = entry.name.toByteArray(StandardCharsets.UTF_8)
            val crc = CRC32().apply { update(entry.bytes) }.value
            val compressed: ByteArray
            val method: Int
            if (entry.stored) {
                compressed = entry.bytes
                method = 0
            } else {
                val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
                deflater.setInput(entry.bytes)
                deflater.finish()
                val tmp = ByteArrayOutputStream(entry.bytes.size)
                val buf = ByteArray(4096)
                while (!deflater.finished()) {
                    val count = deflater.deflate(buf)
                    if (count > 0) tmp.write(buf, 0, count)
                }
                deflater.end()
                compressed = tmp.toByteArray()
                method = 8
            }

            val localOffset = localOut.size()
            val extra = if (entry.stored) {
                val dataStartNoExtra = localOffset + 30 + nameBytes.size
                val pad = (4 - (dataStartNoExtra % 4)) % 4
                ByteArray(pad)
            } else {
                ByteArray(0)
            }

            // Local File Header (30 bytes + name + extra)
            val lfh = ByteBuffer.allocate(30).order(ByteOrder.LITTLE_ENDIAN)
            lfh.putInt(0x04034b50)
            lfh.putShort(20) // version needed
            lfh.putShort(0)  // flags
            lfh.putShort(method.toShort())
            lfh.putShort(0)  // mod time
            lfh.putShort(0x21) // mod date (1980-01-01)
            lfh.putInt(crc.toInt())
            lfh.putInt(compressed.size)
            lfh.putInt(entry.bytes.size)
            lfh.putShort(nameBytes.size.toShort())
            lfh.putShort(extra.size.toShort())
            localOut.write(lfh.array())
            localOut.write(nameBytes)
            if (extra.isNotEmpty()) localOut.write(extra)
            localOut.write(compressed)

            // Central Directory Header (46 bytes + name)
            val cdh = ByteBuffer.allocate(46).order(ByteOrder.LITTLE_ENDIAN)
            cdh.putInt(0x02014b50)
            cdh.putShort(20) // version made by
            cdh.putShort(20) // version needed
            cdh.putShort(0)  // flags
            cdh.putShort(method.toShort())
            cdh.putShort(0)
            cdh.putShort(0x21)
            cdh.putInt(crc.toInt())
            cdh.putInt(compressed.size)
            cdh.putInt(entry.bytes.size)
            cdh.putShort(nameBytes.size.toShort())
            cdh.putShort(0) // extra len
            cdh.putShort(0) // comment len
            cdh.putShort(0) // disk start
            cdh.putShort(0) // internal attrs
            cdh.putInt(0)   // external attrs
            cdh.putInt(localOffset)
            cdOut.write(cdh.array())
            cdOut.write(nameBytes)
        }

        val beforeCd = localOut.toByteArray()
        val cd = cdOut.toByteArray()

        val eocd = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN)
        eocd.putInt(0x06054b50)
        eocd.putShort(0)
        eocd.putShort(0)
        eocd.putShort(entries.size.toShort())
        eocd.putShort(entries.size.toShort())
        eocd.putInt(cd.size)
        eocd.putInt(beforeCd.size)
        eocd.putShort(0)

        return Triple(beforeCd, cd, eocd.array())
    }

    private fun computeV2ChunkedSha256(vararg sections: ByteArray): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        val chunkDigests = ByteArrayOutputStream()
        var totalChunks = 0
        val prefix = ByteArray(5)
        prefix[0] = 0xa5.toByte()

        for (sec in sections) {
            var pos = 0
            while (pos < sec.size) {
                val len = minOf(CHUNK_SIZE_BYTES, sec.size - pos)
                ByteBuffer.wrap(prefix).order(ByteOrder.LITTLE_ENDIAN).putInt(1, len)
                md.reset()
                md.update(prefix)
                md.update(sec, pos, len)
                chunkDigests.write(md.digest())
                pos += len
                totalChunks++
            }
        }

        val topPrefix = ByteArray(5)
        topPrefix[0] = 0x5a.toByte()
        ByteBuffer.wrap(topPrefix).order(ByteOrder.LITTLE_ENDIAN).putInt(1, totalChunks)
        md.reset()
        md.update(topPrefix)
        md.update(chunkDigests.toByteArray())
        return md.digest()
    }

    private fun buildV2BlockValue(contentDigest: ByteArray, identity: SigningIdentity): ByteArray {
        val digestEntry = leLenPrefixed(
            ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(SIG_RSA_PKCS1_V15_SHA256).array() +
                leLenPrefixed(contentDigest)
        )
        val digestsSeq = digestEntry
        val certsSeq = leLenPrefixed(identity.certDer)
        val attrsSeq = ByteArray(0)

        val signedData = leLenPrefixed(digestsSeq) + leLenPrefixed(certsSeq) + leLenPrefixed(attrsSeq)

        val sig = Signature.getInstance("SHA256withRSA")
        sig.initSign(identity.privateKey)
        sig.update(signedData)
        val signatureBytes = sig.sign()

        val sigEntry = leLenPrefixed(
            ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(SIG_RSA_PKCS1_V15_SHA256).array() +
                leLenPrefixed(signatureBytes)
        )
        val publicKeyDer = extractPublicKeySpki(identity.certDer)

        val signer = leLenPrefixed(signedData) +
            leLenPrefixed(sigEntry) +
            leLenPrefixed(publicKeyDer)

        return leLenPrefixed(leLenPrefixed(signer))
    }

    private fun wrapApkSigBlock(id: Int, value: ByteArray): ByteArray {
        val pairLen = 4 + value.size
        val pairsSize = 8 + pairLen
        val sizeField = pairsSize + 8 + 16
        val bb = ByteBuffer.allocate(8 + sizeField).order(ByteOrder.LITTLE_ENDIAN)
        bb.putLong(sizeField.toLong())
        bb.putLong(pairLen.toLong())
        bb.putInt(id)
        bb.put(value)
        bb.putLong(sizeField.toLong())
        bb.put(APK_SIG_BLOCK_MAGIC.toByteArray(StandardCharsets.US_ASCII))
        return bb.array()
    }

    private fun leLenPrefixed(data: ByteArray): ByteArray {
        val bb = ByteBuffer.allocate(4 + data.size).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(data.size)
        bb.put(data)
        return bb.array()
    }

    private fun extractPublicKeySpki(certDer: ByteArray): ByteArray {
        // Walk X.509 Certificate -> TBSCertificate -> 7th element (SubjectPublicKeyInfo)
        val certSeq = readDerChildren(certDer)
        val tbsChildren = readDerChildren(certSeq[0])
        return tbsChildren[6]
    }

    private fun readDerChildren(tlv: ByteArray): List<ByteArray> {
        var pos = 1 // skip tag
        val (len, hdrBytes) = readDerLength(tlv, pos)
        pos += hdrBytes
        val end = pos + len
        val list = mutableListOf<ByteArray>()
        while (pos < end) {
            val start = pos
            val (cLen, cHdr) = readDerLength(tlv, pos + 1)
            val total = 1 + cHdr + cLen
            list.add(tlv.copyOfRange(start, start + total))
            pos += total
        }
        return list
    }

    private fun readDerLength(data: ByteArray, offset: Int): Pair<Int, Int> {
        val first = data[offset].toInt() and 0xFF
        if ((first and 0x80) == 0) return first to 1
        val count = first and 0x7F
        var value = 0
        for (i in 0 until count) {
            value = (value shl 8) or (data[offset + 1 + i].toInt() and 0xFF)
        }
        return value to (1 + count)
    }

    // --- Minimal Self-Signed X.509 v3 & PKCS#7 DER Builder ---
    private val OID_RSA_SHA256 = byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B)
    private val OID_CN = byteArrayOf(0x55, 0x04, 0x03)
    private val OID_SHA256 = byteArrayOf(0x60, 0x86.toByte(), 0x48, 0x01, 0x65, 0x03, 0x04, 0x02, 0x01)
    private val OID_RSA_ENC = byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x01)
    private val OID_DATA = byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x07, 0x01)
    private val OID_SIGNED_DATA = byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x07, 0x02)

    private fun buildSelfSignedCertDer(kp: KeyPair, cn: String): ByteArray {
        val version = derTlv(0xA0, derInt(BigInteger.valueOf(2))) // v3
        val serialBytes = ByteArray(8).also {
            val md = MessageDigest.getInstance("SHA-256").digest(kp.public.encoded)
            System.arraycopy(md, 0, it, 0, 8)
            it[0] = (it[0].toInt() and 0x7F).toByte()
            if (it[0] == 0.toByte()) it[0] = 1
        }
        val serial = derInt(BigInteger(1, serialBytes))
        val sigAlg = derSeq(derOid(OID_RSA_SHA256) + derNull())

        val rdn = derSet(derSeq(derOid(OID_CN) + derUtf8String(cn)))
        val name = derSeq(rdn)

        val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val now = Date()
        val notBefore = derUtcTime(fmt.format(Date(now.time - 86_400_000L)))
        val notAfter = derUtcTime(fmt.format(Date(now.time + 20L * 365L * 86_400_000L)))
        val validity = derSeq(notBefore + notAfter)

        val spki = kp.public.encoded
        val tbs = derSeq(version + serial + sigAlg + name + validity + name + spki)

        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(kp.private)
        signer.update(tbs)
        val sigBits = derBitString(signer.sign())

        return derSeq(tbs + sigAlg + sigBits)
    }

    private fun buildPkcs7SignedData(sfBytes: ByteArray, identity: SigningIdentity): ByteArray {
        val certChildren = readDerChildren(identity.certDer)
        val tbsChildren = readDerChildren(certChildren[0])
        val serialTlv = tbsChildren[1]
        val issuerTlv = tbsChildren[3]

        val sig = Signature.getInstance("SHA256withRSA")
        sig.initSign(identity.privateKey)
        sig.update(sfBytes)
        val signatureBytes = sig.sign()

        val sha256AlgId = derSeq(derOid(OID_SHA256) + derNull())
        val rsaEncAlgId = derSeq(derOid(OID_RSA_ENC) + derNull())

        val issuerAndSerial = derSeq(issuerTlv + serialTlv)
        val signerInfo = derSeq(
            derInt(BigInteger.ONE) +
                issuerAndSerial +
                sha256AlgId +
                rsaEncAlgId +
                derOctetString(signatureBytes)
        )

        val signedData = derSeq(
            derInt(BigInteger.ONE) +
                derSet(sha256AlgId) +
                derSeq(derOid(OID_DATA)) +
                derTlv(0xA0, identity.certDer) +
                derSet(signerInfo)
        )

        return derSeq(derOid(OID_SIGNED_DATA) + derTlv(0xA0, signedData))
    }

    private fun derSeq(content: ByteArray) = derTlv(0x30, content)
    private fun derSet(content: ByteArray) = derTlv(0x31, content)
    private fun derOid(oid: ByteArray) = derTlv(0x06, oid)
    private fun derNull() = byteArrayOf(0x05, 0x00)
    private fun derOctetString(data: ByteArray) = derTlv(0x04, data)
    private fun derUtf8String(s: String) = derTlv(0x0C, s.toByteArray(StandardCharsets.UTF_8))
    private fun derUtcTime(s: String) = derTlv(0x17, s.toByteArray(StandardCharsets.US_ASCII))
    private fun derInt(v: BigInteger) = derTlv(0x02, v.toByteArray())
    private fun derBitString(data: ByteArray) = derTlv(0x03, byteArrayOf(0x00) + data)

    private fun derTlv(tag: Int, content: ByteArray): ByteArray {
        val len = content.size
        val lenBytes = when {
            len < 0x80 -> byteArrayOf(len.toByte())
            len <= 0xFF -> byteArrayOf(0x81.toByte(), len.toByte())
            len <= 0xFFFF -> byteArrayOf(0x82.toByte(), (len shr 8).toByte(), len.toByte())
            else -> byteArrayOf(
                0x83.toByte(),
                (len shr 16).toByte(),
                (len shr 8).toByte(),
                len.toByte()
            )
        }
        val out = ByteArray(1 + lenBytes.size + len)
        out[0] = tag.toByte()
        System.arraycopy(lenBytes, 0, out, 1, lenBytes.size)
        System.arraycopy(content, 0, out, 1 + lenBytes.size, len)
        return out
    }

    private const val B64_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    private fun b64(bytes: ByteArray): String {
        val sb = StringBuilder(((bytes.size + 2) / 3) * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(B64_CHARS[(triple shr 18) and 0x3F])
            sb.append(B64_CHARS[(triple shr 12) and 0x3F])
            sb.append(if (i + 1 < bytes.size) B64_CHARS[(triple shr 6) and 0x3F] else '=')
            sb.append(if (i + 2 < bytes.size) B64_CHARS[triple and 0x3F] else '=')
            i += 3
        }
        return sb.toString()
    }
}
