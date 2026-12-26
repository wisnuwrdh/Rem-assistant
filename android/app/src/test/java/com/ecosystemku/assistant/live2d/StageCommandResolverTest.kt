package com.ecosystemku.assistant.live2d

import com.ecosystemku.assistant.domain.asisten.TargetResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StageCommandResolverTest {

    private val sampleCostumes = CostumeStore.builtInOptions() + listOf(
        CostumeOption(
            id = "wedding_dress",
            displayName = "Wedding Dress",
            isBuiltIn = false,
            modelUrl = "/costumes/wedding_dress/Character.model3.json"
        ),
        CostumeOption(
            id = "summer_dress",
            displayName = "Summer Dress",
            isBuiltIn = false,
            modelUrl = "/costumes/summer_dress/Character.model3.json"
        ),
        CostumeOption(
            id = "baju_tidur",
            displayName = "Baju Tidur",
            isBuiltIn = false,
            modelUrl = "/costumes/baju_tidur/Character.model3.json"
        )
    )

    @Test
    fun resolveCostumeHandlesExactAliasPrefixAmbiguousAndNotFound() {
        val swimsuit = StageCommandResolver.resolveCostume("baju renang", sampleCostumes)
        assertEquals("swimsuit", (swimsuit as TargetResolution.Found).item.id)

        val maid = StageCommandResolver.resolveCostume("ganti ke kostum pelayan", sampleCostumes)
        assertEquals("maid", (maid as TargetResolution.Found).item.id)

        val wedding = StageCommandResolver.resolveCostume("wedding", sampleCostumes)
        assertEquals("wedding_dress", (wedding as TargetResolution.Found).item.id)

        // Ensure stripping "baju " doesn't break costume actually named "Baju Tidur"
        val sleepwear = StageCommandResolver.resolveCostume("baju tidur", sampleCostumes)
        assertEquals("baju_tidur", (sleepwear as TargetResolution.Found).item.id)

        val ambiguous = StageCommandResolver.resolveCostume("dress", sampleCostumes)
        assertTrue(ambiguous is TargetResolution.Ambiguous)
        assertEquals(2, (ambiguous as TargetResolution.Ambiguous).candidates.size)

        assertTrue(StageCommandResolver.resolveCostume("armor besi", sampleCostumes) is TargetResolution.NotFound)
        assertTrue(StageCommandResolver.resolveCostume("   ", sampleCostumes) is TargetResolution.NotFound)
    }

    @Test
    fun resolveParticleHandlesIndonesianSynonymsCombinedDensityAndWordBoundaries() {
        val snowHeavy = StageCommandResolver.resolveParticle("salju lebat")
        assertEquals(StageParticleEffect.SNOW, snowHeavy.effect)
        assertEquals(StageParticleDensity.HIGH, snowHeavy.density)

        val autumn = StageCommandResolver.resolveParticle("daun gugur", "tipis")
        assertEquals(StageParticleEffect.AUTUMN, autumn.effect)
        assertEquals(StageParticleDensity.LOW, autumn.density)

        val fireflies = StageCommandResolver.resolveParticle("kunang-kunang")
        assertEquals(StageParticleEffect.FIREFLIES, fireflies.effect)
        assertNull(fireflies.density)

        val off = StageCommandResolver.resolveParticle("matikan partikel")
        assertEquals(StageParticleEffect.NONE, off.effect)

        val densityOnly = StageCommandResolver.resolveParticle("deras")
        assertNull(densityOnly.effect)
        assertEquals(StageParticleDensity.HIGH, densityOnly.density)

        // Word-boundary check: "tapi" must not match "api" (EMBERS), "coffee" must not match "off" (NONE)
        assertNull(StageCommandResolver.resolveParticle("tapi").effect)
        assertNull(StageCommandResolver.resolveParticle("coffee").effect)
    }

    @Test
    fun resolveStageHiddenParsesHideShowAndUnknown() {
        assertEquals(true, StageCommandResolver.resolveStageHidden("sembunyikan"))
        assertEquals(true, StageCommandResolver.resolveStageHidden("hide"))
        assertEquals(false, StageCommandResolver.resolveStageHidden("tampilkan panggung"))
        assertEquals(false, StageCommandResolver.resolveStageHidden("show"))
        assertNull(StageCommandResolver.resolveStageHidden("besok aja"))
        assertNull(StageCommandResolver.resolveStageHidden(""))
    }
}
