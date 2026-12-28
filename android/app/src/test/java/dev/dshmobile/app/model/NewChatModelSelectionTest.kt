package dev.dshmobile.app.model

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewChatModelSelectionTest {
    private val catalog = ModelCatalog(listOf(
        CatalogModel("provider", "model", "Synthetic model", true,
            listOf(ReasoningEffort("low", "Low"), ReasoningEffort("high", "High")), defaultEffort = "high"),
    ))

    @Test fun `new chat accepts no model choice or a live model and effort`() {
        assertTrue(validNewChatModelSelection(catalog, null))
        assertTrue(validNewChatModelSelection(catalog, ModelSelection("provider", "model")))
        assertTrue(validNewChatModelSelection(catalog, ModelSelection("provider", "model", "high")))
    }

    @Test fun `new chat rejects an unknown model or effort before create`() {
        assertFalse(validNewChatModelSelection(null, ModelSelection("provider", "model", "high")))
        assertFalse(validNewChatModelSelection(catalog, ModelSelection("other", "model", "high")))
        assertFalse(validNewChatModelSelection(catalog, ModelSelection("provider", "other", "high")))
        assertFalse(validNewChatModelSelection(catalog, ModelSelection("provider", "model", "max")))
    }

    @Test fun `old host capabilities omit createModelSelection and keep the picker hidden`() {
        val oldJson = """{"sessions":true,"textPrompt":true,"cancel":true,"liveSnapshots":false,"attachments":false,"questions":false,"approvals":false,"push":false}"""
        val old = Json { ignoreUnknownKeys = true }.decodeFromString<MobileCapabilities>(oldJson)
        assertFalse(old.createModelSelection)
        assertFalse("an older plugin also changes the DSH default", old.sessionModelSelection)
        val new = Json { ignoreUnknownKeys = true }.decodeFromString<MobileCapabilities>(oldJson.replace("\"sessions\":true", "\"sessions\":true,\"createModelSelection\":true"))
        assertTrue(new.createModelSelection)
    }

    @Test fun `catalog reads defaultEffort without requiring it`() {
        val text = """{"items":[{"provider":"provider","id":"model","name":"Synthetic model","reasoningEfforts":[{"id":"high","name":"High"}],"defaultEffort":"high"},{"provider":"provider","id":"plain","name":"Plain"}]}"""
        val value = Json { ignoreUnknownKeys = true }.decodeFromString<ModelCatalog>(text)
        assertTrue(value.items[0].defaultEffort == "high")
        assertTrue(value.items[1].defaultEffort == null)
    }

    @Test fun `current effort uses the explicit choice or the model default`() {
        assertEquals("Low", currentEffortName(ModelSelection("provider", "model", "low"), catalog))
        assertEquals("High", currentEffortName(ModelSelection("provider", "model"), catalog))
        assertEquals("max", currentEffortName(ModelSelection("provider", "model", "max"), null))
        assertNull(currentEffortName(null, catalog))
    }
}
