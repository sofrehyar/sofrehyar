package ir.sofrehyar.domain.nutrition

/**
 * USDA FoodData Central, SR Legacy (April 2018), per 100 g edible portion.
 * Each entry retains its FDC identifier. Generic ingredient matches are approximate:
 * liquid vegetable oil uses soybean oil, yogurt and milk use whole-milk entries,
 * and boneless meat entries use raw edible meat. Values describe ingredients before
 * preparation and do not account for discarded cooking water or absorbed oil.
 * https://fdc.nal.usda.gov/download-datasets/
 */
internal object NutrientReference {
    internal data class Entry(val fdcId: Int, val nutrients: NutrientAmounts)

    val ingredients = mapOf(
        "ing.banana" to Entry(173944, NutrientAmounts(89.0, 1.09, 0.33, 22.84, 2.6, 0.112)),
        "ing.beet" to Entry(169145, NutrientAmounts(43.0, 1.61, 0.17, 9.56, 2.8, 0.027)),
        "ing.bell_pepper" to Entry(170108, NutrientAmounts(26.0, 0.99, 0.3, 6.03, 2.1, 0.059)),
        "ing.black_pepper" to Entry(170931, NutrientAmounts(251.0, 10.39, 3.26, 63.95, 25.3, 1.392)),
        "ing.butter" to Entry(173430, NutrientAmounts(717.0, 0.85, 81.11, 0.06, 0.0, 50.489)),
        "ing.cabbage" to Entry(169975, NutrientAmounts(25.0, 1.28, 0.1, 5.8, 2.5, 0.034)),
        "ing.carrot" to Entry(170393, NutrientAmounts(41.0, 0.93, 0.24, 9.58, 2.8, 0.032)),
        "ing.chicken_breast" to Entry(171077, NutrientAmounts(120.0, 22.5, 2.62, 0.0, 0.0, 0.563)),
        "ing.chicken_thigh" to Entry(173627, NutrientAmounts(121.0, 19.66, 4.12, 0.0, 0.0, 1.097)),
        "ing.cinnamon" to Entry(171320, NutrientAmounts(247.0, 3.99, 1.24, 80.59, 53.1, 0.345)),
        "ing.cucumber" to Entry(168409, NutrientAmounts(15.0, 0.65, 0.11, 3.63, 0.5, 0.037)),
        "ing.egg" to Entry(171287, NutrientAmounts(143.0, 12.56, 9.51, 0.72, 0.0, 3.126)),
        "ing.eggplant" to Entry(169228, NutrientAmounts(25.0, 0.98, 0.18, 5.88, 3.0, 0.034)),
        "ing.flour" to Entry(169761, NutrientAmounts(364.0, 10.33, 0.98, 76.31, 2.7, 0.155)),
        "ing.garlic" to Entry(169230, NutrientAmounts(149.0, 6.36, 0.5, 33.06, 2.1, 0.089)),
        "ing.green_beans" to Entry(169961, NutrientAmounts(31.0, 1.83, 0.22, 6.97, 2.7, 0.05)),
        "ing.lemon_juice" to Entry(167747, NutrientAmounts(22.0, 0.35, 0.24, 6.9, 0.3, 0.04)),
        "ing.lentil" to Entry(172420, NutrientAmounts(352.0, 24.63, 1.06, 63.35, 10.7, 0.154)),
        "ing.lentil_cooked" to Entry(172421, NutrientAmounts(116.0, 9.02, 0.38, 20.13, 7.9, 0.053)),
        "ing.lettuce" to Entry(169249, NutrientAmounts(15.0, 1.36, 0.15, 2.87, 1.3, 0.02)),
        "ing.mayonnaise" to Entry(171009, NutrientAmounts(680.0, 0.96, 74.85, 0.57, 0.0, 11.703)),
        "ing.milk" to Entry(171265, NutrientAmounts(61.0, 3.15, 3.25, 4.8, 0.0, 1.865)),
        "ing.mung_bean" to Entry(174256, NutrientAmounts(347.0, 23.86, 1.15, 62.62, 16.3, 0.348)),
        "ing.mushroom" to Entry(169251, NutrientAmounts(22.0, 3.09, 0.34, 3.26, 1.0, 0.05)),
        "ing.olive_oil" to Entry(171413, NutrientAmounts(884.0, 0.0, 100.0, 0.0, 0.0, 13.808)),
        "ing.onion" to Entry(170000, NutrientAmounts(40.0, 1.1, 0.1, 9.34, 1.7, 0.042)),
        "ing.orange" to Entry(169097, NutrientAmounts(47.0, 0.94, 0.12, 11.75, 2.4, 0.015)),
        "ing.parsley" to Entry(170416, NutrientAmounts(36.0, 2.97, 0.79, 6.33, 3.3, 0.132)),
        "ing.potato" to Entry(170026, NutrientAmounts(77.0, 2.05, 0.09, 17.49, 2.1, 0.025)),
        "ing.rice" to Entry(169756, NutrientAmounts(365.0, 7.13, 0.66, 79.95, 1.3, 0.18)),
        "ing.rice_flour" to Entry(169714, NutrientAmounts(366.0, 5.95, 1.42, 80.13, 2.4, 0.386)),
        "ing.salt" to Entry(173468, NutrientAmounts(0.0, 0.0, 0.0, 0.0, 0.0, 0.0)),
        "ing.spinach" to Entry(168462, NutrientAmounts(23.0, 2.86, 0.39, 3.63, 2.2, 0.063)),
        "ing.sugar" to Entry(169655, NutrientAmounts(387.0, 0.0, 0.0, 99.98, 0.0, 0.0)),
        "ing.tomato" to Entry(170457, NutrientAmounts(18.0, 0.88, 0.2, 3.89, 1.2, 0.028)),
        "ing.tomato_paste" to Entry(170459, NutrientAmounts(82.0, 4.32, 0.47, 18.91, 4.1, 0.1)),
        "ing.turmeric" to Entry(172231, NutrientAmounts(312.0, 9.68, 3.25, 67.14, 22.7, 1.838)),
        "ing.vegetable_oil" to Entry(171411, NutrientAmounts(884.0, 0.0, 100.0, 0.0, 0.0, 15.65)),
        "ing.walnut" to Entry(170187, NutrientAmounts(654.0, 15.23, 65.21, 13.71, 6.7, 6.126)),
        "ing.water" to Entry(173647, NutrientAmounts(0.0, 0.0, 0.0, 0.0, 0.0, 0.0)),
        "ing.yogurt" to Entry(171284, NutrientAmounts(61.0, 3.47, 3.25, 4.66, 0.0, 2.096)),
        "ing.zucchini" to Entry(169291, NutrientAmounts(17.0, 1.21, 0.32, 3.11, 1.0, 0.084)),
    )
}
