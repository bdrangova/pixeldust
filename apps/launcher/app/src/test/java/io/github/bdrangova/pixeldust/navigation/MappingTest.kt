package io.github.bdrangova.pixeldust.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class MappingTest {
    @Test fun everyLayoutKeepsAllActionsAvailableAndHintsMatch() {
        for (confirm in listOf(false, true)) for (details in listOf(false, true)) {
            val mapping = Mapping(confirm, details)
            assertEquals(Action.entries.toSet(), Button.entries.map(mapping::action).toSet())
            assertEquals(Action.Open, mapping.action(mapping.confirm))
            assertEquals(Action.Back, mapping.action(mapping.back))
            assertEquals(Action.Favorite, mapping.action(mapping.star))
            assertEquals(Action.Details, mapping.action(mapping.info))
        }
    }

    @Test fun defaultButtonsMatchTheFooter() {
        assertEquals(Action.Open, Mapping().action(Button.A))
        assertEquals(Action.Back, Mapping().action(Button.B))
        assertEquals(Action.Favorite, Mapping().action(Button.X))
        assertEquals(Action.Details, Mapping().action(Button.Y))
    }
}
