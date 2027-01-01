package io.github.simonhalvdansson.elsewhere

import io.github.simonhalvdansson.diorama.AppearancePreferences.Scene
import io.github.simonhalvdansson.diorama.SceneLight
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ViewpointTest {
    @Test fun roundTripEveryScene() {
        for (scene in Scene.entries) for (lens in 0..2) {
            val saved = Viewpoint(scene, -1, false, lens)
            assertEquals(saved, Viewpoint.read(saved.encode()))
        }
    }

    @Test fun safeFallbackForMissingOrInvalidSettings() {
        for (value in listOf(null, "OLD", "UNKNOWN/1440/MAYBE/-1")) {
            assertEquals(Viewpoint(), Viewpoint.read(value))
        }
        assertEquals(Viewpoint(Scene.AMSTERDAM, 735, false, 2), Viewpoint.read("RETIRED/735/false/2"))
        assertEquals(Viewpoint(scene = Scene.BERLIN), Viewpoint.read("BERLIN/-2/true/3"))
    }

    @Test fun automaticLightUsesDeviceTimeAndManualLightStaysFixed() {
        val now = LocalTime.of(23, 59, 59)
        assertEquals(SceneLight.fixed(1439), Viewpoint(minute = -1).light(now))
        assertEquals(SceneLight.fixed(0), Viewpoint(minute = -1).light(LocalTime.MIDNIGHT))
        assertEquals(SceneLight.fixed(390), Viewpoint(minute = 390).light(now))
    }
}
