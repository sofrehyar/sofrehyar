package ir.sofrehyar.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import ir.sofrehyar.core.data.db.SofrehyarDatabase
import ir.sofrehyar.core.data.repository.RoomCatalogRepository
import ir.sofrehyar.core.data.repository.RoomCatalogStore
import ir.sofrehyar.core.data.repository.RoomInventoryRepository
import ir.sofrehyar.core.data.settings.DataStoreSettingsRepository
import ir.sofrehyar.domain.content.CatalogStore
import ir.sofrehyar.domain.content.CatalogSync
import ir.sofrehyar.domain.inventory.IngredientSearch
import ir.sofrehyar.domain.inventory.InventoryManager
import ir.sofrehyar.domain.inventory.InventoryOverview
import ir.sofrehyar.domain.repository.CatalogRepository
import ir.sofrehyar.domain.repository.Clock
import ir.sofrehyar.domain.repository.InventoryRepository
import ir.sofrehyar.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.time.LocalDate
import javax.inject.Singleton

/** Device clock in the phone's own time zone (Iran is UTC+03:30 with no DST since 1401). */
object SystemClock : Clock {
    override fun todayEpochDay(): Long = LocalDate.now().toEpochDay()
    override fun nowMillis(): Long = System.currentTimeMillis()
}

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides @Singleton
    fun database(@ApplicationContext context: Context): SofrehyarDatabase = SofrehyarDatabase.build(context)

    @Provides @Singleton
    fun preferences(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    @Provides fun context(@ApplicationContext context: Context): Context = context

    @Provides fun io(): CoroutineDispatcher = Dispatchers.IO

    @Provides fun clock(): Clock = SystemClock

    @Provides fun inventoryRepository(impl: RoomInventoryRepository): InventoryRepository = impl

    @Provides fun catalogRepository(impl: RoomCatalogRepository): CatalogRepository = impl

    @Provides fun catalogStore(impl: RoomCatalogStore): CatalogStore = impl

    @Provides fun settingsRepository(impl: DataStoreSettingsRepository): SettingsRepository = impl

    // Domain classes are plain Kotlin with no DI annotations; they are wired here.

    @Provides @Singleton
    fun ingredientSearch(catalog: CatalogRepository) = IngredientSearch(catalog)

    @Provides @Singleton
    fun inventoryManager(inventory: InventoryRepository, catalog: CatalogRepository, search: IngredientSearch, clock: Clock) =
        InventoryManager(inventory, catalog, search, clock)

    @Provides @Singleton
    fun inventoryOverview(inventory: InventoryRepository, catalog: CatalogRepository, settings: SettingsRepository, clock: Clock) =
        InventoryOverview(inventory, catalog, settings, clock)

    @Provides fun catalogSync(store: CatalogStore) = CatalogSync(store)
}
