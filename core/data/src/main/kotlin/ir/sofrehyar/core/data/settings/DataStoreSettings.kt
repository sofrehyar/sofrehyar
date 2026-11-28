package ir.sofrehyar.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import ir.sofrehyar.domain.repository.CookingPreferences
import ir.sofrehyar.domain.repository.CookingPreferencesRepository
import ir.sofrehyar.domain.model.InventorySettings
import ir.sofrehyar.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    private val store: DataStore<Preferences>,
) : SettingsRepository {

    override fun observeInventorySettings(): Flow<InventorySettings> =
        store.data.map { it.toInventorySettings() }.distinctUntilChanged()

    override suspend fun inventorySettings(): InventorySettings = observeInventorySettings().first()

    suspend fun setWarnDays(days: Int) {
        InventorySettings(warnDays = days) // validates the range
        store.edit { it[WARN_DAYS] = days }
    }

    suspend fun setStaleDays(days: Int) {
        InventorySettings(staleDays = days)
        store.edit { it[STALE_DAYS] = days }
    }

    private fun Preferences.toInventorySettings(): InventorySettings {
        val defaults = InventorySettings()
        // Values written by an older or tampered backup are clamped rather than crashing.
        val warn = (this[WARN_DAYS] ?: defaults.warnDays).coerceIn(1, 30)
        val stale = (this[STALE_DAYS] ?: defaults.staleDays).coerceIn(3, 90)
        return InventorySettings(warnDays = warn, staleDays = stale)
    }

    companion object {
        val WARN_DAYS = intPreferencesKey("inventory_warn_days")
        val STALE_DAYS = intPreferencesKey("inventory_stale_days")
    }
}

@Singleton
class DataStoreCookingPreferences @Inject constructor(
    private val store: DataStore<Preferences>,
) : CookingPreferencesRepository {

    override fun observe(): Flow<CookingPreferences> = store.data.map { p ->
        CookingPreferences(
            servings = (p[SERVINGS] ?: 4).coerceIn(1, 12),
            maxMinutes = p[MAX_MINUTES]?.takeIf { it > 0 },
            staples = p[STAPLES] ?: CookingPreferences.DEFAULT_STAPLES,
            excluded = p[EXCLUDED] ?: emptySet(),
        )
    }.distinctUntilChanged()

    override suspend fun setServings(servings: Int) {
        require(servings in 1..12)
        store.edit { it[SERVINGS] = servings }
    }

    override suspend fun setMaxMinutes(minutes: Int?) {
        store.edit { it[MAX_MINUTES] = minutes ?: 0 }
    }

    override suspend fun setAll(prefs: CookingPreferences) {
        store.edit {
            it[SERVINGS] = prefs.servings.coerceIn(1, 12)
            it[MAX_MINUTES] = prefs.maxMinutes ?: 0
            it[STAPLES] = prefs.staples
            it[EXCLUDED] = prefs.excluded
        }
    }

    companion object {
        val SERVINGS = intPreferencesKey("cook_servings")
        val MAX_MINUTES = intPreferencesKey("cook_max_minutes")
        val STAPLES = stringSetPreferencesKey("cook_staples")
        val EXCLUDED = stringSetPreferencesKey("cook_excluded")
    }
}
