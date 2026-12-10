package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.AdoxColorMission200
import com.voyagersquare.rfilm.film.AgfaVista200
import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.HarmanPhoenix200
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdoxColorMission200Test {

    private val mission = AdoxColorMission200.Profile
    private val vista = AgfaVista200.Profile
    private val phoenix = HarmanPhoenix200.Profile

    @Test
    fun missionIsRegisteredAsFixedIso200ColorNegative() {
        assertEquals(mission.id, FilmCatalog.byId("adox_color_mission_200").id)
        assertTrue(mission.isColor)
        assertEquals(200, mission.nominalIso)
        assertEquals(listOf(200), mission.allowedIsoOptions())
        assertEquals(200, mission.ratedAtIso(400).nominalIso)
    }

    @Test
    fun missionHasPunchierContrastAndAirierGrainThanVistaWhileCleanerThanPhoenix() {
        // Punchier, more slide-like contrast & tighter latitude than Agfa Vista 200
        assertTrue(mission.contrast > vista.contrast)
        assertTrue(mission.shoulderRollOff < vista.shoulderRollOff)

        // "Airy" sandy organic grain: more prominent than Vista 200, finer than experimental Phoenix 200
        assertTrue(mission.grainStrength > vista.grainStrength)
        assertTrue(mission.grainStrength < phoenix.grainStrength)
        assertTrue(mission.grainDensityCells < vista.grainDensityCells)
        assertTrue(mission.grainDensityCells > phoenix.grainDensityCells)
        assertTrue(mission.colorGrainChroma > vista.colorGrainChroma)

        // Intact anti-halation layer (far less bloom than maskless Phoenix 200)
        assertTrue(mission.bloomStrength < phoenix.bloomStrength * 0.35f)
    }

    @Test
    fun missionDyeMatrixIsRowNormalizedWithBlazingRedsWarmPeachyHighlightsAndZoneVMidtones() {
        val m = mission.colorMatrix
        for (row in 0 until 3) {
            val rowSum = m[row * 3] + m[row * 3 + 1] + m[row * 3 + 2]
            assertEquals(1.0f, rowSum, 0.001f)
        }

        // Pronounced scarlet-red separation + luminous warm-peachy highlight cast
        assertTrue(mission.colorMatrix[0] >= 1.15f)
        assertTrue(mission.channelGammaR < 0.96f)
        assertTrue(mission.paperTintR > mission.paperTintG && mission.paperTintG > mission.paperTintB)
        assertTrue(mission.saturation > vista.saturation)

        val black = mission.evaluateToneCurve(0.0f)
        val midGrey = mission.evaluateToneCurve(0.18f)
        val highlight = mission.evaluateToneCurve(0.95f)
        assertEquals(mission.blackFloor, black, 0.002f)
        assertTrue("Expected Zone V mid-grey near 0.45..0.58, got $midGrey", midGrey in 0.45f..0.58f)
        assertTrue(highlight > midGrey && highlight <= mission.whitePoint)
    }
}
