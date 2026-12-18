package io.github.jameskrape.hearth

import android.app.Application
import android.os.Build
import android.content.ComponentCallbacks2
import io.github.jameskrape.hearth.apps.packageInfo
import io.github.jameskrape.hearth.updates.UpdateService
import io.github.jameskrape.hearth.updates.UpdateInstaller
import io.github.jameskrape.hearth.updates.GitHubUpdateService
import io.github.jameskrape.hearth.updates.AndroidUpdateInstaller
import io.github.jameskrape.hearth.apps.AppCatalog
import io.github.jameskrape.hearth.apps.AppLauncher
import io.github.jameskrape.hearth.apps.ArtworkLoader
import io.github.jameskrape.hearth.apps.CachingArtworkLoader
import io.github.jameskrape.hearth.apps.IntentAppLauncher
import io.github.jameskrape.hearth.apps.PackageManagerAppCatalog
import io.github.jameskrape.hearth.prefs.DataStorePrefsRepository
import io.github.jameskrape.hearth.prefs.FavoritesOps
import io.github.jameskrape.hearth.prefs.PrefsRepository
import io.github.jameskrape.hearth.system.AndroidDisplayFactsReader
import io.github.jameskrape.hearth.system.AndroidSystemRoutes
import io.github.jameskrape.hearth.system.AndroidTvInputs
import io.github.jameskrape.hearth.system.DisplayFactsReader
import io.github.jameskrape.hearth.system.SystemRoutes
import io.github.jameskrape.hearth.theme.AndroidThemeCatalog
import io.github.jameskrape.hearth.theme.ThemeCatalog
import io.github.jameskrape.hearth.system.TvInputs
import io.github.jameskrape.hearth.ui.state.UiLogic
import io.github.jameskrape.hearth.weather.FileWeatherCache
import io.github.jameskrape.hearth.weather.OpenMeteoClient
import io.github.jameskrape.hearth.weather.WeatherRepository
import io.github.jameskrape.hearth.weather.WeatherService
import io.github.jameskrape.hearth.weather.WeatherSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import kotlinx.coroutines.launch

/**
 * The production [AppContainer]: one instance per process, built in [HearthApp.onCreate].
 * Every dependency is a hand-wired singleton sharing one application [scope], which lives
 * as long as the process (a failing child does not cancel its siblings).
 *
 * On creation it starts the catalog (first scan plus package broadcasts) and runs
 * [seedFavoritesOnce]. The container is the only place that seeds; the view model just waits
 * for [io.github.jameskrape.hearth.prefs.HearthPrefs.seeded].
 */
class DefaultAppContainer(app: Application) : AppContainer {
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val catalogImpl = PackageManagerAppCatalog(app, scope)
    private val artworkImpl = CachingArtworkLoader(app, scope)

    override val catalog: AppCatalog get() = catalogImpl
    override val artwork: ArtworkLoader get() = artworkImpl
    override val launcher: AppLauncher = IntentAppLauncher(app)
    override val prefs: PrefsRepository = DataStorePrefsRepository.create(app, scope)
    override val systemRoutes: SystemRoutes = AndroidSystemRoutes(app)
    override val displayFacts: DisplayFactsReader = AndroidDisplayFactsReader(app)

    /** Opt-in weather. Makes no request unless the user turned it on and chose a city. */
    override val weather: WeatherService = WeatherRepository(
        api = OpenMeteoClient(),
        cache = FileWeatherCache(File(app.cacheDir, "weather.json")),
        settings = prefs.prefs.map { WeatherSettings(it.weatherEnabled, it.weatherPlace) },
        scope = scope,
    )

    /** Theme packs: bundled and installed; the first scan starts now. */
    override val themes: ThemeCatalog = AndroidThemeCatalog(app, scope)
    /** HDMI inputs; empty on devices without them (decision 0007). */
    private val tvInputsImpl = AndroidTvInputs(app, scope)
    override val tvInputs: TvInputs get() = tvInputsImpl

    /** Manual updates only: construction and returning to Home never contact GitHub. */
    override val updates: UpdateService = GitHubUpdateService(
        directory = File(app.cacheDir, "updates"),
        currentVersionCode = app.packageManager.packageInfo(app.packageName).let {
            if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else {
                @Suppress("DEPRECATION")
                it.versionCode.toLong()
            }
        },
        sdkInt = Build.VERSION.SDK_INT,
        scope = scope,
    )
    override val updateInstaller: UpdateInstaller = AndroidUpdateInstaller(app)

    init {
        catalogImpl.start()
        tvInputsImpl.start()
        scope.launch { seedFavoritesOnce(prefs, catalog) }
    }

    fun onTrimMemory(level: Int) {
        artworkImpl.onTrimMemory(level)
        // In the background the theme's decoded layers (up to 32 MB) are the largest thing Hearth holds.
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) themes.release()
    }
}

/**
 * First-run seeding, owned by the container: the first time the catalog lists any app, the
 * favorites become its TV apps in label order and prefs are marked seeded. Waiting for a
 * non-empty catalog means a first scan that finds nothing (or fails) does not lock in an empty
 * list; Home shows "No apps found" meanwhile (see HearthViewModel.home). [FavoritesOps.seed] is
 * a no-op once seeded, so this is safe on every start.
 */
internal suspend fun seedFavoritesOnce(prefs: PrefsRepository, catalog: AppCatalog) {
    if (prefs.prefs.first().seeded) return
    val apps = catalog.apps.first { it.isNotEmpty() }
    prefs.update { p -> FavoritesOps.seed(p, UiLogic.seedCandidates(apps)) }
}
