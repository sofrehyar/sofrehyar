package ir.sofrehyar.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import ir.sofrehyar.core.data.content.ContentInstaller
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import javax.inject.Inject

@HiltAndroidApp
class SofrehyarApp : Application() {

    @Inject lateinit var contentInstaller: ContentInstaller

    private val appScope = CoroutineScope(SupervisorJob())

    /** Screens await this before their first catalog read; it is a no-op when content is current. */
    lateinit var contentReady: Deferred<Unit>
        private set

    override fun onCreate() {
        super.onCreate()
        contentReady = appScope.async { contentInstaller.installBundledContent(); Unit }
    }
}
