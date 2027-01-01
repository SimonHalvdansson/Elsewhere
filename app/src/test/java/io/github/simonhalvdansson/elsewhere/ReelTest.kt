package io.github.simonhalvdansson.elsewhere

import io.github.simonhalvdansson.diorama.AppearancePreferences.Scene
import org.junit.Assert.assertEquals
import org.junit.Test

class ReelTest {
    private val installed = listOf(Scene.ALPINE, Scene.AMSTERDAM, Scene.BERLIN)

    @Test fun bothEndsOfTheStripHaveNeighbours() {
        val reel = Reel(installed, Scene.AMSTERDAM)
        assertEquals(Scene.BERLIN, reel[reel.start(Scene.ALPINE) - 1])
        assertEquals(Scene.ALPINE, reel[reel.start(Scene.BERLIN) + 1])
        for (place in installed) assertEquals(place, reel[reel.start(place)])
    }

    @Test fun previewHasItsOwnPageUntilTheCityIsAvailable() {
        val preview = Reel(installed, Scene.AACHEN)
        val index = preview.start(Scene.AACHEN)
        assertEquals(Scene.AACHEN, preview[index])
        assertEquals(Scene.BERLIN, preview[index - 1])
        assertEquals(Scene.ALPINE, preview[index + 1])

        val here = Reel(installed + Scene.AACHEN, Scene.AACHEN)
        assertEquals(preview.size, here.size)
        assertEquals(Scene.AACHEN, here[here.start(Scene.AACHEN)])
    }

    @Test fun installingAnotherCityKeepsTheCurrentSelection() {
        val after = Reel(listOf(Scene.AACHEN) + installed, Scene.ALPINE)
        assertEquals(Scene.BERLIN, after[after.start(Scene.BERLIN)])
    }

    @Test fun searchesIgnoreAccentsAndCase() {
        assertEquals("a coruna", normalized("A Coruña"))
        assertEquals("lodz", normalized("Łódź"))
        assertEquals("tromso", normalized("Tromsø"))
        assertEquals("mirrors edge", normalized("Mirror’s Edge"))
        assertEquals(normalized("Mirror’s Edge"), normalized("Mirror's Edge"))
    }
}
