package ir.sofrehyar.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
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
