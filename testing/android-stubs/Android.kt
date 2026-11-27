package android.content
import java.io.InputStream
class AssetManager { fun open(name: String): InputStream = TODO() }
abstract class Context {
    abstract val applicationContext: Context
    abstract val assets: AssetManager
    abstract val filesDir: java.io.File
}
