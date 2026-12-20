package io.github.bdrangova.pixeldust.launch

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ChoicesTest {
    @Test fun oneTimeDoesNotOverwriteCopyOrSystemAcrossRestart() {
        val once = Runner("one", "Once")
        val own = Runner("copy", "Specific", companion = true)
        val default = Runner("default", "Inherited")
        val original = Choices(mapOf("Internal/Moon" to own), mapOf("GBA" to default))
        val choices = Json.decodeFromString<Choices>(Json.encodeToString(original))
        assertEquals(once, choices.resolve("Internal/Moon", "GBA", once))
        assertEquals(own, choices.resolve("Internal/Moon", "GBA"))
        assertEquals(default, choices.resolve("SD/Moon", "GBA"))
        assertNull(choices.resolve("SD/Moon", "NES"))
    }
}
