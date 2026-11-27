package ir.sofrehyar.domain.content

import ir.sofrehyar.core.common.JsonException
import ir.sofrehyar.domain.model.StorageType
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Checks the real content/ingredients.json that ships in the app. */
class BundledCatalogTest {

    private fun bundled(): CatalogBundle {
        val text = javaClass.getResourceAsStream("/ingredients.json")!!.bufferedReader(Charsets.UTF_8).readText()
        return CatalogJson.parse(text)
    }

    @Test
    fun bundledCatalogParsesAndPassesValidation() {
        val b = bundled()
        assertEquals(emptyList(), CatalogSync.validate(b))
        assertTrue(b.ingredients.size >= 100)
        assertTrue(b.categories.any { it.isHighRisk })
    }

    @Test
    fun nonPerishableItemsAreNotKeptColdByDefault() {
        // A staple that is assumed always available must be something that keeps in the cupboard.
        val wrong = bundled().ingredients.filter { !it.isPerishable && !it.isGroup && it.defaultStorage != StorageType.PANTRY }
        assertEquals(emptyList(), wrong.map { it.id })
    }

    @Test
    fun parserRejectsTyposAndBadValues() {
        val base = """{"contentVersion":1,"categories":[{"id":"cat.a","nameFa":"الف","sortOrder":1}],"ingredients":[%s]}"""
        assertFailsWith<JsonException> {
            CatalogJson.parse(base.format("""{"id":"ing.a","nameFa":"الف","category":"cat.a","dimension":"MASS","parnet":"x"}"""))
        }
        assertFailsWith<JsonException> {
            CatalogJson.parse(base.format("""{"id":"ing.a","nameFa":"الف","category":"cat.a","dimension":"WEIGHT"}"""))
        }
        assertFailsWith<JsonException> {
            CatalogJson.parse(base.format("""{"id":"ing.a","nameFa":"الف","category":"cat.a"}"""))
        }
        assertFailsWith<JsonException> { CatalogJson.parse("""{"contentVersion":1,""") }
        val ok = CatalogJson.parse(
            base.format("""{"id":"ing.a","nameFa":"الف","category":"cat.a","dimension":"COUNT","gramsPerPiece":50,"aliases":["ب"]}"""),
        )
        assertEquals("الف", ok.ingredients.single().nameFa)
        assertEquals(50.0, ok.ingredients.single().bridge.gramsPerPiece)
        assertEquals("ب", ok.aliases.single().alias)
    }
}
