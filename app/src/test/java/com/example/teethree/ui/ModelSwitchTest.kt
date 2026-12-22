package com.example.teethree.ui

import com.example.teethree.data.ModelSelection
import com.example.teethree.data.T3Model
import com.example.teethree.data.T3Provider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ModelSwitchTest {
    private fun options(raw: String) = Json.parseToJsonElement(raw).jsonArray

    private val effort =
        options(
            """[{"id":"fastMode","type":"boolean","currentValue":false},
                {"id":"reasoningEffort","type":"select","label":"Effort","options":[
                  {"id":"low","label":"Low"},{"id":"high","label":"High","isDefault":true}]}]"""
        )

    private val codex =
        T3Provider(
            "codex",
            "Codex",
            listOf(
                T3Model("gpt-5.5", "GPT-5.5", isDefault = true, optionDescriptors = effort),
                T3Model("gpt-5.4", "GPT-5.4", isDefault = false),
                T3Model("gpt-5.4-mini", "GPT-5.4 Mini", isDefault = false),
                T3Model("gpt-5.3-codex", "GPT-5.3 Codex", isDefault = false),
            ),
            available = true,
        )

    @Test
    fun theSwitchNamesTheModelAndHowHardItThinks() {
        assertEquals("GPT-5.5 · high", activeModelLabel(codex, ModelSelection("codex", "gpt-5.5")))
        assertEquals(
            "GPT-5.5 · low",
            activeModelLabel(codex, ModelSelection("codex", "gpt-5.5", options("""[{"id":"reasoningEffort","value":"low"}]"""))),
        )
        // No effort to choose: just the name. A model the catalogue lost: its slug.
        assertEquals("GPT-5.4", activeModelLabel(codex, ModelSelection("codex", "gpt-5.4")))
        assertEquals("gpt-9", activeModelLabel(codex, ModelSelection("codex", "gpt-9")))
    }

    @Test
    fun aRoleOfReasoningWinsOverTheUsualIds() {
        val model =
            T3Model(
                "m",
                "M",
                isDefault = true,
                optionDescriptors =
                    options(
                        """[{"id":"effort","type":"select","options":[{"id":"a","label":"A","isDefault":true}]},
                            {"id":"depth","type":"select","role":"reasoning","options":[{"id":"deep","label":"Deep","isDefault":true}]}]"""
                    ),
            )
        assertEquals("Deep", effortLabel(model, null))
        assertNull(effortLabel(T3Model("plain", "Plain", isDefault = true), null))
        // A switch that is on or off says nothing about effort.
        assertNull(
            effortLabel(
                T3Model("t", "T", isDefault = true, optionDescriptors = options("""[{"id":"reasoning","type":"boolean","currentValue":true}]""")),
                null,
            )
        )
    }

    @Test
    fun everyPlaceNamesTheModelAsTheSwitchDoes() {
        val claude = T3Provider("claude", "Claude", listOf(T3Model("opus", "Claude Opus 4.6", isDefault = true)), available = true)
        val providers = listOf(codex, claude)
        assertEquals("GPT-5.5", selectedModelName(providers, ModelSelection("codex", "gpt-5.5")))
        assertEquals("Opus 4.6", selectedModelName(providers, ModelSelection("claude", "opus")))
        // A model the catalogue lost, or a provider that is not there: its id.
        assertEquals("gpt-9", selectedModelName(providers, ModelSelection("codex", "gpt-9")))
        assertEquals("gpt-5.5", selectedModelName(emptyList(), ModelSelection("codex", "gpt-5.5")))
    }

    @Test
    fun providerNamesComeOffTheFrontOfModelNames() {
        val claude = T3Provider("claude", "Claude", listOf(T3Model("opus", "Claude Opus 4.6", isDefault = true)), available = true)
        assertEquals("Opus 4.6", shortModelName(claude.models.first(), "opus", claude))
        // Only a whole word, and never the whole name.
        assertEquals("Claudette", shortModelName(T3Model("x", "Claudette", isDefault = false), "x", claude))
        assertEquals("Claude", shortModelName(T3Model("x", "Claude", isDefault = false), "x", claude))
        assertEquals("slug-only", shortModelName(null, "slug-only", claude))
    }

    @Test
    fun quickSwitchesOfferTheModelJustLeftThenTheDefaultThenTheCatalogue() {
        assertEquals(
            listOf("gpt-5.4", "gpt-5.4-mini"),
            quickModels(codex, "gpt-5.5", recent = emptyList()).map { it.slug },
        )
        assertEquals(
            listOf("gpt-5.5", "gpt-5.4"),
            quickModels(codex, "gpt-5.3-codex", recent = emptyList()).map { it.slug },
        )
        assertEquals(
            listOf("gpt-5.3-codex", "gpt-5.5"),
            quickModels(codex, "gpt-5.4", recent = listOf("gpt-5.3-codex", "gone")).map { it.slug },
        )
        // The model at work is never offered, even when it was used before.
        assertEquals(
            listOf("gpt-5.5", "gpt-5.4-mini"),
            quickModels(codex, "gpt-5.4", recent = listOf("gpt-5.4")).map { it.slug },
        )
        assertEquals(emptyList<String>(), quickModels(codex.copy(models = codex.models.take(1)), "gpt-5.5", emptyList()))
    }

    @Test
    fun aModelsOwnOptionsStayBehindWhenSwitchingAway() {
        val tuned = ModelSelection("codex", "gpt-5.5", options("""[{"id":"reasoningEffort","value":"low"}]"""))
        assertEquals(ModelSelection("codex", "gpt-5.4", null), switchedModel(tuned, "gpt-5.4"))
        assertSame(tuned, switchedModel(tuned, "gpt-5.5"))
    }

    private val claude =
        T3Provider(
            "claude",
            "Claude",
            listOf(
                T3Model("opus-4.6", "Claude Opus 4.6", isDefault = true),
                T3Model("sonnet-4.6", "Claude Sonnet 4.6", isDefault = false),
            ),
            available = true,
        )

    private val gemini =
        T3Provider("gemini", "Gemini", listOf(T3Model("gemini-3", "Gemini 3", isDefault = false)), available = true)

    @Test
    fun aNewTaskOffersTheOtherProvidersDefaultsFirst() {
        val picks = newTaskQuickModels(listOf(codex, claude, gemini), ModelSelection("codex", "gpt-5.5"))
        // Each other provider's default (its first model when it names none), in their order.
        assertEquals(listOf("claude" to "opus-4.6", "gemini" to "gemini-3"), picks.map { (p, m) -> p.instanceId to m.slug })
        assertEquals("Opus 4.6", shortModelName(picks[0].second, picks[0].second.slug, picks[0].first))
        // Only the provider and a version: the name stays whole.
        assertEquals("Gemini 3", shortModelName(picks[1].second, picks[1].second.slug, picks[1].first))
    }

    @Test
    fun withOneProviderANewTaskOffersItsOtherModels() {
        val picks = newTaskQuickModels(listOf(codex), ModelSelection("codex", "gpt-5.4"))
        assertEquals(listOf("gpt-5.5", "gpt-5.4-mini"), picks.map { it.second.slug })
        // One other provider leaves room for one of the current provider's own.
        val mixed = newTaskQuickModels(listOf(claude, gemini), ModelSelection("claude", "opus-4.6"))
        assertEquals(listOf("gemini-3", "sonnet-4.6"), mixed.map { it.second.slug })
    }
}
