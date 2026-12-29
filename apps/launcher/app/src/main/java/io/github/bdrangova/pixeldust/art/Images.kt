package io.github.bdrangova.pixeldust.art

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

internal fun decode(bytes: ByteArray, maxEdge: Int = 512): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
        val size = info.size
        val edge = maxOf(size.width, size.height)
        if (info.isAnimated || edge > 8192 || size.width.toLong() * size.height > 24000000)
            throw BadImage("Choose a smaller still image")
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        if (edge > maxEdge) decoder.setTargetSize(
            (size.width * maxEdge / edge).coerceAtLeast(1), (size.height * maxEdge / edge).coerceAtLeast(1))
    }

internal fun Bitmap.png(): ByteArray = ByteArrayOutputStream().use {
    check(compress(Bitmap.CompressFormat.PNG, 100, it))
    it.toByteArray()
}
