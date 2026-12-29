package io.github.bdrangova.pixeldust.personalization

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bdrangova.pixeldust.art.decode
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeProbe {
    @Test fun importBoundaries() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val assets = instrumentation.context.assets
        val cache = instrumentation.targetContext.cacheDir
        val cases = JSONObject(assets.open("cases.json").bufferedReader().use { it.readText() })
        assertEquals(21, cases.length())
        for (name in cases.keys()) {
            val spec = cases.getJSONObject(name)
            val accept = spec.getBoolean("accept")
            repeat(if (accept) 4 else 1) { run ->
                val folder = kotlin.io.path.createTempDirectory(cache.toPath(), "probe").toFile()
                var allocated = 0L
                var largest = 0
                var decodeNs = 0L
                var count = 0
                val sample = try {
                    val start = System.nanoTime()
                    val result = runCatching {
                        assets.open("$name.zip").use { input ->
                            readTheme(input, folder) { bytes ->
                                val before = System.nanoTime()
                                val bitmap = decode(bytes, ThemeLimits.renderEdge)
                                decodeNs += System.nanoTime() - before
                                val size = bitmap.allocationByteCount
                                bitmap.recycle()
                                allocated += size
                                largest = maxOf(size, largest)
                                File(folder, "theme${++count}.img").apply { writeBytes(bytes) }.name
                            }
                        }
                    }
                    val micros = (System.nanoTime() - start) / 1000
                    val failure = result.exceptionOrNull()
                    if (accept) {
                        result.getOrThrow()
                        assertEquals(name, spec.getInt("images"), count)
                    } else {
                        check(failure is ThemeError || failure is IllegalArgumentException) { "$name: $failure" }
                    }
                    check(folder.listFiles()!!.size == count)
                    "$name run=$run us=$micros total=$allocated largest=$largest accepted=${result.isSuccess} decodeUs=${decodeNs / 1000}"
                } finally {
                    check(folder.deleteRecursively())
                }
                Log.i("ThemeProbe", sample)
            }
        }
        Log.i("ThemeProbe", "complete")
    }
}
