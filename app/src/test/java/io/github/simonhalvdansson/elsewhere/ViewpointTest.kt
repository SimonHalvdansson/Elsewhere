package io.github.simonhalvdansson.elsewhere

import io.github.simonhalvdansson.diorama.AppearancePreferences.Scene
import io.github.simonhalvdansson.diorama.HillsideLight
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
        assertEquals(Viewpoint(scene = Scene.BERLIN), Viewpoint.read("BERLIN/-2/true/3"))
    }

    @Test fun automaticLightUsesDeviceTimeAndManualLightStaysFixed() {
        val now = LocalTime.of(23, 59, 59)
        assertEquals(HillsideLight.fixed(1439), Viewpoint(minute = -1).light(now))
        assertEquals(HillsideLight.fixed(0), Viewpoint(minute = -1).light(LocalTime.MIDNIGHT))
        assertEquals(HillsideLight.fixed(390), Viewpoint(minute = 390).light(now))
    }
}
