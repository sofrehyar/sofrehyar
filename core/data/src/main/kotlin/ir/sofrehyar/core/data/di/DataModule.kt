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
import ir.sofrehyar.core.data.settings.DataStoreCookingPreferences
import ir.sofrehyar.core.data.repository.AssetRecipeRepository
import ir.sofrehyar.core.data.repository.RoomFavoritesRepository
import ir.sofrehyar.core.data.repository.RoomCookingHistoryRepository
import ir.sofrehyar.core.data.repository.RoomBackupStore
import ir.sofrehyar.core.data.content.ContentGate
import ir.sofrehyar.core.data.content.ContentInstaller
import ir.sofrehyar.domain.recommend.CookingHistoryRepository
import ir.sofrehyar.domain.recommend.CookingService
import ir.sofrehyar.domain.recommend.TransactionRunner
import androidx.room.withTransaction
import ir.sofrehyar.domain.recommend.SuggestionsService
import ir.sofrehyar.domain.repository.CookingPreferencesRepository
import ir.sofrehyar.domain.repository.FavoritesRepository
import ir.sofrehyar.domain.repository.RecipeRepository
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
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

    @Provides fun recipeRepository(impl: AssetRecipeRepository): RecipeRepository = impl
    @Provides fun favoritesRepository(impl: RoomFavoritesRepository): FavoritesRepository = impl
    @Provides fun historyRepository(impl: RoomCookingHistoryRepository): CookingHistoryRepository = impl
    @Provides fun cookingPreferences(impl: DataStoreCookingPreferences): CookingPreferencesRepository = impl
    @Provides fun backupStore(impl: RoomBackupStore): ir.sofrehyar.domain.backup.BackupStore = impl

    @Provides @Singleton
    fun suggestions(
        recipes: RecipeRepository, catalog: CatalogRepository, inventory: InventoryRepository, settings: SettingsRepository,
        prefs: CookingPreferencesRepository, history: CookingHistoryRepository, clock: Clock,
    ) = SuggestionsService(
        recipes, catalog, inventory, settings, prefs, history, clock,
        ticks = flow { while (true) { emit(Unit); delay(60_000) } },
        computeOn = Dispatchers.Default,
    )

    @Provides @Singleton
    fun cooking(
        inventory: InventoryRepository, history: CookingHistoryRepository, catalog: CatalogRepository, clock: Clock,
        settings: SettingsRepository, db: SofrehyarDatabase,
    ) = CookingService(
        inventory, history, catalog, clock,
        settings = { settings.inventorySettings() },
        transaction = object : TransactionRunner {
            override suspend fun <T> run(block: suspend () -> T): T = db.withTransaction { block() }
        },
    )

    @Provides @Singleton
    fun contentInstaller(
        context: Context, sync: CatalogSync, search: IngredientSearch, gate: ContentGate, io: CoroutineDispatcher,
        recipes: AssetRecipeRepository,
    ) = ContentInstaller(context, sync, search, gate, io, recipes)
}
