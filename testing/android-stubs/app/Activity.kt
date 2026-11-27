@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.activity
abstract class ComponentActivity : android.content.Context() {
    override val applicationContext: android.content.Context get() = this
    override val assets: android.content.AssetManager get() = TODO()
    override val filesDir: java.io.File get() = TODO()
    open fun onCreate(savedInstanceState: android.os.Bundle?) {}
    fun setContentView(v: android.view.View) {}
    fun getString(id: Int): String = ""
}
