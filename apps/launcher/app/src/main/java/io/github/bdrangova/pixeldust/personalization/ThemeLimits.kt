package io.github.bdrangova.pixeldust.personalization

import java.nio.ByteBuffer

internal object ThemeLimits {
    const val archiveBytes = 16 * 1024 * 1024
    const val expandedBytes = 24 * 1024 * 1024
    const val manifestBytes = 32 * 1024
    const val imageBytes = 8 * 1024 * 1024
    const val images = 8
    const val sourceEdge = 8192
    const val sourcePixels = 24_000_000
    const val renderEdge = 1920
    const val decodedBytes = 32 * 1024 * 1024

    // Charge each distinct path before staging. ImageDecoder still validates the full PNG.
    fun cost(png: ByteArray): Long {
        require(png.size >= 33)
        val header = ByteBuffer.wrap(png)
        require(header.long == -8552249625308161526L) // PNG signature
        require(header.int == 13 && header.int == 0x49484452) // IHDR
        val width = header.int
        val height = header.int
        val edge = maxOf(width, height)
        require(width > 0 && height > 0)
        if (edge > sourceEdge || width.toLong() * height > sourcePixels)
            throw ThemeError("Wallpaper exceeds 8192 pixels per side or 24 million pixels.")
        fun scaled(side: Int) = if (edge <= renderEdge) side else (side * renderEdge / edge).coerceAtLeast(1)
        val bytesPerPixel = if (header.get().toInt() == 16) 8L else 4L
        return bytesPerPixel * scaled(width) * scaled(height)
    }
}
