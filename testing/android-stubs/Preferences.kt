@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.datastore.preferences.core
import androidx.datastore.core.DataStore
abstract class Preferences {
    class Key<T>(val name: String)
    abstract operator fun <T> get(key: Key<T>): T?
}
class MutablePreferences : Preferences() {
    override fun <T> get(key: Key<T>): T? = TODO()
    operator fun <T> set(key: Key<T>, value: T) {}
}
fun intPreferencesKey(name: String) = Preferences.Key<Int>(name)
fun stringPreferencesKey(name: String) = Preferences.Key<String>(name)
fun booleanPreferencesKey(name: String) = Preferences.Key<Boolean>(name)
suspend fun DataStore<Preferences>.edit(transform: suspend (MutablePreferences) -> Unit): Preferences = TODO()
object PreferenceDataStoreFactory { fun create(produceFile: () -> java.io.File): DataStore<Preferences> = TODO() }
fun stringSetPreferencesKey(name: String) = Preferences.Key<Set<String>>(name)
