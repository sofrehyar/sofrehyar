package ir.sofrehyar.domain.inventory

import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.fakes.FakeClock
import ir.sofrehyar.domain.fakes.InMemoryCatalog
import ir.sofrehyar.domain.fakes.InMemoryInventory
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.StorageType
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QuickPickTest {
    private val catalog = InMemoryCatalog()
    private val inventory = InMemoryInventory()
    private val manager = InventoryManager(inventory, catalog, IngredientSearch(catalog), FakeClock())

    @Test
    fun addsPickedItemsWithoutAmountsAndSkipsWhatIsAlreadyThere() = runBlocking<Unit> {
        manager.add(AddTarget.Catalog("ing.egg"), ItemInput(Quantity(6.0, MeasureUnit.PIECE), StorageType.FRIDGE))
        val saved = QuickPick.addAll(listOf("ing.egg", "ing.rice", "ing.onion", "ing.onion", "ing.nope"), manager, catalog, inventory)
        assertEquals(2, saved)
        val byId = inventory.items.associateBy { (it.ref as IngredientRef.Catalog).ingredientId }
        assertEquals(setOf("ing.egg", "ing.rice", "ing.onion"), byId.keys)
        assertEquals(Quantity(6.0, MeasureUnit.PIECE), byId.getValue("ing.egg").quantity, "existing item untouched")
        assertNull(byId.getValue("ing.rice").quantity)
        assertEquals(StorageType.PANTRY, byId.getValue("ing.rice").storage, "usual storage place")
    }
}
