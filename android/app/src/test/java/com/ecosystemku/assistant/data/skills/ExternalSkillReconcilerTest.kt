package com.ecosystemku.assistant.data.skills

import com.ecosystemku.assistant.data.local.SkillEntity
import com.ecosystemku.assistant.data.local.SkillSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalSkillReconcilerTest {

    @Test
    fun resolveSlugPrefixesWithExtWhenCollidingWithBuiltinOrInternal() {
        val occupied = setOf("cucimoney-financial-advisor", "copywriting-pro")
        assertEquals(
            "ext-cucimoney-financial-advisor",
            ExternalSkillSlugResolver.resolveSlug("cucimoney-financial-advisor", occupied)
        )
        assertEquals(
            "ext-copywriting-pro",
            ExternalSkillSlugResolver.resolveSlug("Copywriting Pro", occupied)
        )
        assertEquals(
            "audit-seo",
            ExternalSkillSlugResolver.resolveSlug("Audit SEO", occupied)
        )
    }

    @Test
    fun computeStaleActionPromotesRemovedExternalSkillWhenInternalRefsExist() {
        val removedWithInternal = SkillEntity(
            id = "ext-notes",
            title = "Ext Notes",
            sourceType = SkillSourceType.EXTERNAL_SAF,
            enabled = true
        )
        val removedWithoutInternal = SkillEntity(
            id = "old-skill",
            title = "Old Skill",
            sourceType = SkillSourceType.EXTERNAL_SAF,
            enabled = true
        )

        assertEquals(
            RemovedExternalAction.PROMOTE_TO_INTERNAL,
            ExternalSkillSlugResolver.decideRemovedExternalAction(removedWithInternal, internalChunkCount = 3)
        )
        assertEquals(
            RemovedExternalAction.DELETE,
            ExternalSkillSlugResolver.decideRemovedExternalAction(removedWithoutInternal, internalChunkCount = 0)
        )
    }

    @Test
    fun shouldRechunkChecksHashAndModifiedTimestamp() {
        assertFalse(
            ExternalSkillSlugResolver.needsReindex(
                existingHash = "abc123",
                existingModifiedAt = 5000L,
                incomingHash = "abc123",
                incomingModifiedAt = 5000L
            )
        )
        assertTrue(
            ExternalSkillSlugResolver.needsReindex(
                existingHash = "abc123",
                existingModifiedAt = 5000L,
                incomingHash = "def456",
                incomingModifiedAt = 5000L
            )
        )
        assertTrue(
            ExternalSkillSlugResolver.needsReindex(
                existingHash = null,
                existingModifiedAt = null,
                incomingHash = "abc123",
                incomingModifiedAt = 5000L
            )
        )
    }
}
