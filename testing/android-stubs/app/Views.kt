@file:Suppress("unused", "UNUSED_PARAMETER")
package android.view
open class View(c: android.content.Context) {
    var textDirection: Int = 0
    fun setPadding(l: Int, t: Int, r: Int, b: Int) {}
    companion object { const val TEXT_DIRECTION_RTL = 4 }
}
