#!/usr/bin/env bash
# Build an isolated launcher with offline SteamGridDB responses.
set -euo pipefail
export PATH="$JAVA_HOME/bin:$PATH"
mkdir -p build/art-fixture
cd build/art-fixture
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
(
    cd ../../apps/launcher
    cp -R gradle gradlew gradle.properties settings.gradle.kts "$work/"
    if [[ -f VERSION ]]; then cp VERSION "$work/"; fi
    mkdir "$work/app"
    cp -R app/src app/build.gradle.kts "$work/app/"
)
(
    cd "$work"
    python3 - <<'PY'
from pathlib import Path
def replace(file, old, new):
    path = Path(file)
    text = path.read_text()
    if text.count(old) != 1:
        raise ValueError(f"Check the test substitution in {file}")
    path.write_text(text.replace(old, new))
replace('app/build.gradle.kts', 'applicationIdSuffix = ".dev"', 'applicationIdSuffix = ".artcheck"')
replace('app/src/debug/res/values/strings.xml', 'Pixeldust Dev', 'Pixeldust Art Test')
art = 'app/src/main/java/io/github/bdrangova/pixeldust/art/'
replace(art+'SteamGrid.kt', '= ::request', '= ::fixture')
# Slow the fixture disk operations to make navigating away reproducible.
replace(art+'ArtStore.kt', 'fun cacheBytes() = cached()', 'fun cacheBytes() = run { Thread.sleep(1000); cached() }')
replace(art+'ArtStore.kt', 'fun clear() = cached()', 'fun clear() = run { Thread.sleep(2000); cached() }')
with open(art+'SteamGrid.kt','a') as source:
    source.write('''
private var firstTitle: String? = null
private fun fixture(url: String, key: String?): ByteArray {
    Thread.sleep(400)
    if (key == "invalid") throw ArtError(statusError(401))
    if (key == "slow") throw ArtError(statusError(429))
    if (key == "offline") throw java.net.UnknownHostException()
    val data = when {
        "/search/" in url -> {
            val term = java.net.URLDecoder.decode(url.substringAfterLast('/'), "UTF-8")
            if (key == "review" && firstTitle == null) firstTitle = term
            if (key == "review") Json.encodeToString(listOf(Match(if (term == firstTitle) 33 else 44, term)))
            else if (term == "missing") "[]"
            else if (term == "Twins") """[{"id":11,"name":"Twins","release_date":978307200},{"id":22,"name":"Twins","release_date":1262304000}]"""
            else Json.encodeToString(listOf(Match(11, term)))
        }
        "/games/steam/" in url -> """{"id":11,"name":"Example"}"""
        "/game/" in url -> {
            val grid = url.substringAfter("/game/").substringBefore("?")
            val (path, width, height) = when {
                "600x900" in url -> Triple("grid", 300, 450)
                "460x215" in url -> Triple("grid", 460, 215)
                "/heroes/" in url -> Triple("hero", 480, 155)
                "/logos/" in url -> Triple("logo", 320, 100)
                "/icons/" in url -> Triple("icon", 128, 128)
                else -> Triple("grid", 256, 256)
            }
            val candidates = when (grid) {
                "33" -> listOf("broken1", "broken2", "broken3")
                "44" -> listOf("bad%zz", "broken", "22")
                else -> listOf(grid, "broken", if (grid == "11") "22" else "11")
            }
            if (key == "empty" && "512x512" in url) "[]"
            else Json.encodeToString(candidates.map {
                Cover("https://cdn2.steamgriddb.com/$path/${width}x${height}/$it.png", width, height)
            })
        }
        else -> {
            check(key == null)
            if ("broken" in url) return byteArrayOf(1,2)
            val (w, h) = url.split('/').dropLast(1).last().split('x').map { it.toInt() }
            val image = android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888)
            image.eraseColor(if ("22.png" in url) 0xff17af95.toInt() else 0xffaf1744.toInt())
            if (w != h) {
                val paint = android.graphics.Paint().apply { color = 0xfff0b462.toInt() }
                android.graphics.Canvas(image).drawRect(0f, 0f, w * 0.6f, h * 0.3f, paint)
            }
            if ("/logo/" in url) {
                image.eraseColor(android.graphics.Color.TRANSPARENT)
                val ink = android.graphics.Paint().apply { color = android.graphics.Color.WHITE; textSize = 50f }
                android.graphics.Canvas(image).drawText("TWINS", 75f, 68f, ink)
            }
            return image.png()
        }
    }
    return ("""{"data":$data}""").toByteArray()
}
''')
PY
    ./gradlew :app:assembleDebug
)
cp "$work/app/build/outputs/apk/debug/app-debug.apk" launcher.apk
