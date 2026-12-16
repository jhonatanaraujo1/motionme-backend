package com.motionme.media

/** Le a tag Orientation (0x0112) do EXIF de um JPEG. Qualquer anomalia => 1 (sem rotacao). Nunca lanca. */
internal object ExifOrientation {
    fun read(jpeg: ByteArray): Int = try {
        parse(jpeg)
    } catch (e: Exception) {
        1
    }

    private fun u8(b: ByteArray, i: Int) = b[i].toInt() and 0xFF

    private fun parse(b: ByteArray): Int {
        if (b.size < 4 || u8(b, 0) != 0xFF || u8(b, 1) != 0xD8) return 1
        var i = 2
        while (i + 4 <= b.size) {
            if (u8(b, i) != 0xFF) return 1
            val marker = u8(b, i + 1)
            if (marker == 0xDA || marker == 0xD9) return 1 // inicio dos dados da imagem: sem EXIF antes
            val len = (u8(b, i + 2) shl 8) or u8(b, i + 3)
            if (len < 2 || i + 2 + len > b.size) return 1
            if (marker == 0xE1 && len >= 16 && String(b, i + 4, 4, Charsets.ISO_8859_1) == "Exif") {
                return tiffOrientation(b, i + 10, i + 2 + len)
            }
            i += 2 + len
        }
        return 1
    }

    private fun tiffOrientation(b: ByteArray, tiff: Int, end: Int): Int {
        val little = when {
            u8(b, tiff) == 'I'.code && u8(b, tiff + 1) == 'I'.code -> true
            u8(b, tiff) == 'M'.code && u8(b, tiff + 1) == 'M'.code -> false
            else -> return 1
        }
        fun u16(p: Int) = if (little) u8(b, p) or (u8(b, p + 1) shl 8) else (u8(b, p) shl 8) or u8(b, p + 1)
        fun u32(p: Int) = if (little) u16(p) or (u16(p + 2) shl 16) else (u16(p) shl 16) or u16(p + 2)
        val ifd = tiff + u32(tiff + 4)
        if (ifd < tiff || ifd + 2 > end) return 1
        val count = u16(ifd)
        for (n in 0 until count) {
            val e = ifd + 2 + n * 12
            if (e + 12 > end) return 1
            if (u16(e) == 0x0112) {
                val v = u16(e + 8)
                return if (v in 1..8) v else 1
            }
        }
        return 1
    }
}
