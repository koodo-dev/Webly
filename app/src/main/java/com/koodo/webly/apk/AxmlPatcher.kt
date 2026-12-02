package com.koodo.webly.apk

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Edits a compiled (binary XML) AndroidManifest.xml: rewrites strings in its string pool and
 * sets android:versionCode. Everything else (attributes, resource ids) is copied unchanged, so
 * the result is equivalent to aapt2's --rename-manifest-package.
 */
object AxmlPatcher {
    private const val RES_XML_TYPE = 0x0003
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val UTF8_FLAG = 0x100
    private const val ATTR_VERSION_CODE = 0x0101021b

    fun patch(manifest: ByteArray, transform: (String) -> String, versionCode: Int?): ByteArray {
        val bb = ByteBuffer.wrap(manifest).order(ByteOrder.LITTLE_ENDIAN)
        require(bb.getShort(0).toInt() == RES_XML_TYPE) { "Not a binary XML file" }
        val xmlHeaderSize = bb.getShort(2).toInt()
        val poolStart = xmlHeaderSize
        require(bb.getShort(poolStart).toInt() == RES_STRING_POOL_TYPE) { "String pool not found" }
        val poolSize = bb.getInt(poolStart + 4)

        val strings = readPool(bb, poolStart)
        val newStrings = strings.strings.map(transform)
        val newPool = writePool(strings, newStrings)

        val rest = manifest.copyOfRange(poolStart + poolSize, manifest.size)
        val out = ByteBuffer.allocate(xmlHeaderSize + newPool.size + rest.size).order(ByteOrder.LITTLE_ENDIAN)
        out.put(manifest, 0, xmlHeaderSize)
        out.put(newPool)
        out.put(rest)
        out.putInt(4, out.capacity())
        val result = out.array()
        if (versionCode != null) setVersionCode(result, xmlHeaderSize + newPool.size, versionCode)
        return result
    }

    private class Pool(
        val strings: List<String>,
        val utf8: Boolean,
        val flags: Int,
        val styleCount: Int,
        val styleOffsets: ByteArray,
        val styleData: ByteArray,
    )

    private fun readPool(bb: ByteBuffer, start: Int): Pool {
        val headerSize = bb.getShort(start + 2).toInt()
        val size = bb.getInt(start + 4)
        val stringCount = bb.getInt(start + 8)
        val styleCount = bb.getInt(start + 12)
        val flags = bb.getInt(start + 16)
        val stringsStart = bb.getInt(start + 20)
        val stylesStart = bb.getInt(start + 24)
        val utf8 = flags and UTF8_FLAG != 0
        val offsetsAt = start + headerSize
        val strings = (0 until stringCount).map { i ->
            val off = start + stringsStart + bb.getInt(offsetsAt + i * 4)
            if (utf8) readUtf8(bb, off) else readUtf16(bb, off)
        }
        val styleOffsets = ByteArray(styleCount * 4).also {
            bb.copyAt(offsetsAt + stringCount * 4, it)
        }
        val styleData = if (styleCount > 0 && stylesStart > 0) {
            ByteArray(size - stylesStart).also { bb.copyAt(start + stylesStart, it) }
        } else ByteArray(0)
        return Pool(strings, utf8, flags, styleCount, styleOffsets, styleData)
    }

    private fun readUtf8(bb: ByteBuffer, at: Int): String {
        var p = at
        // UTF-16 length (skipped), then UTF-8 byte length; each is 1 or 2 bytes.
        p += if (bb.get(p).toInt() and 0x80 != 0) 2 else 1
        val b0 = bb.get(p).toInt() and 0xFF
        val len: Int
        if (b0 and 0x80 != 0) { len = ((b0 and 0x7F) shl 8) or (bb.get(p + 1).toInt() and 0xFF); p += 2 } else { len = b0; p += 1 }
        val bytes = ByteArray(len)
        bb.copyAt(p, bytes)
        return String(bytes, Charsets.UTF_8)
    }

    private fun readUtf16(bb: ByteBuffer, at: Int): String {
        var p = at
        val u0 = bb.getShort(p).toInt() and 0xFFFF
        val len: Int
        if (u0 and 0x8000 != 0) { len = ((u0 and 0x7FFF) shl 16) or (bb.getShort(p + 2).toInt() and 0xFFFF); p += 4 } else { len = u0; p += 2 }
        val chars = CharArray(len) { bb.getChar(p + it * 2) }
        return String(chars)
    }

    private fun encodeUtf8(s: String): ByteArray {
        val bytes = s.toByteArray(Charsets.UTF_8)
        val out = java.io.ByteArrayOutputStream()
        fun len(n: Int) {
            if (n > 0x7F) { out.write(((n shr 8) and 0x7F) or 0x80); out.write(n and 0xFF) } else out.write(n)
        }
        len(s.length)
        len(bytes.size)
        out.write(bytes)
        out.write(0)
        return out.toByteArray()
    }

    private fun encodeUtf16(s: String): ByteArray {
        val bb = ByteBuffer.allocate(4 + s.length * 2 + 2).order(ByteOrder.LITTLE_ENDIAN)
        if (s.length > 0x7FFF) { bb.putShort((((s.length shr 16) and 0x7FFF) or 0x8000).toShort()); bb.putShort((s.length and 0xFFFF).toShort()) }
        else bb.putShort(s.length.toShort())
        s.forEach { bb.putChar(it) }
        bb.putShort(0)
        return bb.array().copyOf(bb.position())
    }

    private fun writePool(pool: Pool, strings: List<String>): ByteArray {
        val encoded = strings.map { if (pool.utf8) encodeUtf8(it) else encodeUtf16(it) }
        val data = java.io.ByteArrayOutputStream()
        val offsets = IntArray(strings.size)
        encoded.forEachIndexed { i, e -> offsets[i] = data.size(); data.write(e) }
        while (data.size() % 4 != 0) data.write(0)
        val headerSize = 28
        val stringsStart = headerSize + strings.size * 4 + pool.styleCount * 4
        val stylesStart = if (pool.styleCount > 0) stringsStart + data.size() else 0
        val total = stringsStart + data.size() + pool.styleData.size
        val bb = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        bb.putShort(RES_STRING_POOL_TYPE.toShort()).putShort(headerSize.toShort()).putInt(total)
        bb.putInt(strings.size).putInt(pool.styleCount).putInt(pool.flags).putInt(stringsStart).putInt(stylesStart)
        offsets.forEach { bb.putInt(it) }
        bb.put(pool.styleOffsets)
        bb.put(data.toByteArray())
        bb.put(pool.styleData)
        return bb.array()
    }

    /** Finds android:versionCode on the <manifest> element and sets its integer value. */
    private fun setVersionCode(xml: ByteArray, firstChunk: Int, code: Int) {
        val bb = ByteBuffer.wrap(xml).order(ByteOrder.LITTLE_ENDIAN)
        // Resource map: attribute name index -> resource id.
        var p = firstChunk
        var resIds = IntArray(0)
        while (p < xml.size) {
            val type = bb.getShort(p).toInt() and 0xFFFF
            val headerSize = bb.getShort(p + 2).toInt()
            val size = bb.getInt(p + 4)
            if (type == 0x0180) resIds = IntArray((size - headerSize) / 4) { bb.getInt(p + headerSize + it * 4) }
            if (type == RES_XML_START_ELEMENT_TYPE) {
                val ext = p + headerSize
                val attrStart = bb.getShort(ext + 8).toInt()
                val attrSize = bb.getShort(ext + 10).toInt()
                val attrCount = bb.getShort(ext + 12).toInt()
                for (i in 0 until attrCount) {
                    val a = ext + attrStart + i * attrSize
                    val nameIdx = bb.getInt(a + 4)
                    if (nameIdx in resIds.indices && resIds[nameIdx] == ATTR_VERSION_CODE) {
                        bb.putInt(a + 16, code) // Res_value.data (typed int)
                        return
                    }
                }
                return // only the root <manifest> element is relevant
            }
            p += size
        }
    }

    private fun ByteBuffer.copyAt(pos: Int, dst: ByteArray) {
        for (i in dst.indices) dst[i] = get(pos + i)
    }
}
