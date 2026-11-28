package ir.sofrehyar.domain.inventory

import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.repository.CatalogRepository
import ir.sofrehyar.domain.repository.InventoryRepository

/**
 * «انتخاب سریع»: the most common things in an Iranian kitchen, ticked in one go and saved with
 * no amount and no date. Reviews of similar apps name tedious entry as the main reason people
 * abandon inventory apps; this is the answer. Staples (salt, oil, water...) are not listed:
 * they are always assumed present.
 */
object QuickPick {

    data class Group(val title: String, val ingredientIds: List<String>)

    val GROUPS = listOf(
        Group("گوشت، مرغ و تخم‌مرغ", listOf("ing.egg", "ing.chicken_breast", "ing.chicken_thigh", "ing.whole_chicken", "ing.ground_beef", "ing.beef_stew", "ing.lamb_stew", "ing.tuna_can")),
        Group("لبنیات", listOf("ing.yogurt", "ing.white_cheese", "ing.milk", "ing.kashk", "ing.butter", "ing.doogh")),
        Group("سبزی و صیفی", listOf("ing.onion", "ing.potato", "ing.tomato", "ing.garlic", "ing.eggplant", "ing.carrot", "ing.bell_pepper", "ing.zucchini", "ing.spinach", "ing.cucumber", "ing.lemon")),
        Group("سبزی خوردن و پخت", listOf("ing.ghormeh_herbs", "ing.kuku_herbs", "ing.parsley", "ing.dill", "ing.mint_dried")),
        Group("برنج، نان و حبوبات", listOf("ing.rice", "ing.pasta", "ing.lavash", "ing.barbari", "ing.flour", "ing.lentil", "ing.split_pea", "ing.red_bean", "ing.chickpea", "ing.chickpea_cooked", "ing.beans_cooked")),
        Group("چاشنی و دم‌دستی", listOf("ing.tomato_paste", "ing.dried_lime", "ing.saffron", "ing.lemon_juice", "ing.cinnamon", "ing.walnut")),
    )

    val ALL_IDS: List<String> = GROUPS.flatMap { it.ingredientIds }

    /** Catalog ids already in the inventory (any state), shown as ticked and not added twice. */
    suspend fun present(inventory: InventoryRepository): Set<String> =
        inventory.getAll().mapNotNull { (it.ref as? IngredientRef.Catalog)?.ingredientId }.toSet()

    /**
     * Adds each picked ingredient with an unknown amount at its usual storage place.
     * Returns how many were saved; ones already present or unknown to the catalog are skipped.
     */
    suspend fun addAll(ids: Collection<String>, manager: InventoryManager, catalog: CatalogRepository, inventory: InventoryRepository): Int {
        val already = present(inventory)
        var saved = 0
        for (id in ids.distinct()) {
            if (id in already) continue
            val ing = catalog.ingredient(id) ?: continue
            val r = manager.add(AddTarget.Catalog(id), ItemInput(quantity = null, storage = ing.defaultStorage))
            if (r is SaveResult.Saved) saved++
        }
        return saved
    }
}
