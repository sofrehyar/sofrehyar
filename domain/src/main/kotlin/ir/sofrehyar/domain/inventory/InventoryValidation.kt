package ir.sofrehyar.domain.inventory

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.core.common.UnitBridge

/**
 * Everything that can be wrong with an inventory entry. [message] is the text shown under
 * the field, in the app's calm tone: say what to do, never blame the user.
 */
enum class InventoryProblem(val message: String, val blocking: Boolean = true) {
    UNKNOWN_INGREDIENT("این ماده پیدا نشد. دوباره از فهرست انتخابش کنید."),
    CUSTOM_NAME_BLANK("نام ماده را بنویسید."),
    CUSTOM_NAME_TOO_LONG("نام ماده حداکثر ۴۰ حرف باشد."),
    CUSTOM_MATCHES_CATALOG("این ماده در فهرست هست. از فهرست انتخابش کنید تا در پیشنهاد غذا هم حساب شود."),
    CUSTOM_IS_GROUP("این نام یک دسته است. نوع دقیقش را از فهرست انتخاب کنید، مثلاً گوساله یا گوسفندی."),
    UNKNOWN_CATEGORY("یک دسته برای ماده انتخاب کنید."),
    QUANTITY_ZERO("مقدار صفر است. اگر تمام شده، لازم نیست ثبتش کنید؛ اگر نمی‌دانید، خالی بگذارید."),
    QUANTITY_TOO_LARGE("این مقدار خیلی زیاد به نظر می‌رسد. واحد را دوباره نگاه کنید."),
    UNIT_INCOMPATIBLE("این واحد برای این ماده مناسب نیست. یک واحد دیگر انتخاب کنید."),
    PURCHASE_IN_FUTURE("تاریخ خرید نمی‌تواند بعد از امروز باشد."),
    OPENED_IN_FUTURE("تاریخ باز شدن نمی‌تواند بعد از امروز باشد."),
    OPENED_BEFORE_PURCHASE("تاریخ باز شدن قبل از تاریخ خرید است."),
    EXPIRY_BEFORE_PURCHASE("تاریخ انقضا قبل از تاریخ خرید است. یکی از دو تاریخ را درست کنید."),
    EXPIRY_TOO_FAR("تاریخ انقضا بیش از ده سال بعد است. تاریخ را دوباره نگاه کنید."),
    NOTE_TOO_LONG("یادداشت حداکثر ۲۰۰ حرف باشد."),
    STORAGE_CHANGED_CHECK_DATE("جای نگهداری عوض شد. تاریخ انقضای تازه را ثبت کنید، یا اگر نمی‌دانید خالی بگذارید."),
    ITEM_NOT_FOUND("این قلم دیگر در موجودی نیست."),

    /** Not blocking: the user can confirm and save an already-expired item. */
    ALREADY_EXPIRED("تاریخ انقضای این ماده گذشته است. باز هم ثبت شود؟", blocking = false),
}

class InventoryValidationException(val problems: List<InventoryProblem>) :
    IllegalArgumentException(problems.joinToString { it.name })

internal object InventoryValidation {
    const val MAX_CUSTOM_NAME = 40
    const val MAX_NOTE = 200
    const val MAX_EXPIRY_DAYS_AHEAD = 3_650L

    /** Upper sanity limits per dimension, in base units (g, ml, pieces). */
    private fun maxBase(d: Dimension): Double = when (d) {
        Dimension.MASS -> 200_000.0
        Dimension.VOLUME -> 200_000.0
        Dimension.COUNT -> 2_000.0
    }

    /**
     * A quantity may use another dimension than the ingredient's (eggs in grams) only when the
     * catalog has an honest bridge for it; otherwise matching could not use it.
     */
    fun checkQuantity(
        quantity: Quantity?,
        ingredientDimension: Dimension,
        bridge: UnitBridge,
        out: MutableList<InventoryProblem>,
    ) {
        if (quantity == null) return
        val base = quantity.toBaseIn(ingredientDimension, bridge)
        if (base == null) {
            out += InventoryProblem.UNIT_INCOMPATIBLE
            return
        }
        if (quantity.isZero()) out += InventoryProblem.QUANTITY_ZERO
        else if (base > maxBase(ingredientDimension)) out += InventoryProblem.QUANTITY_TOO_LARGE
    }

    fun checkDates(
        purchase: Long?,
        opened: Long?,
        expiry: Long?,
        today: Long,
        confirmExpired: Boolean,
        out: MutableList<InventoryProblem>,
    ) {
        if (purchase != null && purchase > today) out += InventoryProblem.PURCHASE_IN_FUTURE
        if (opened != null && opened > today) out += InventoryProblem.OPENED_IN_FUTURE
        if (opened != null && purchase != null && opened < purchase) out += InventoryProblem.OPENED_BEFORE_PURCHASE
        if (expiry != null) {
            if (purchase != null && expiry < purchase) out += InventoryProblem.EXPIRY_BEFORE_PURCHASE
            if (expiry - today > MAX_EXPIRY_DAYS_AHEAD) out += InventoryProblem.EXPIRY_TOO_FAR
            if (expiry < today && !confirmExpired && InventoryProblem.EXPIRY_BEFORE_PURCHASE !in out) {
                out += InventoryProblem.ALREADY_EXPIRED
            }
        }
    }

    fun checkNote(note: String?, out: MutableList<InventoryProblem>) {
        if (note != null && note.length > MAX_NOTE) out += InventoryProblem.NOTE_TOO_LONG
    }
}
