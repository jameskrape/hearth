package io.github.jameskrape.hearth

import io.github.jameskrape.hearth.apps.AppCatalog
import io.github.jameskrape.hearth.apps.AppLauncher
import io.github.jameskrape.hearth.apps.ArtworkLoader
import io.github.jameskrape.hearth.prefs.PrefsRepository
import io.github.jameskrape.hearth.system.DisplayFactsReader
import io.github.jameskrape.hearth.system.SystemRoutes
import io.github.jameskrape.hearth.theme.ThemeCatalog
import io.github.jameskrape.hearth.system.TvInputs
import io.github.jameskrape.hearth.weather.WeatherService
import io.github.jameskrape.hearth.updates.UpdateService
import io.github.jameskrape.hearth.updates.UpdateInstaller

/** Hand-wired dependencies; no DI framework. Built once in [HearthApp]. */
interface AppContainer {
    val catalog: AppCatalog
    val artwork: ArtworkLoader
    val launcher: AppLauncher
    val prefs: PrefsRepository
    val systemRoutes: SystemRoutes
    val displayFacts: DisplayFactsReader
    val weather: WeatherService
    val themes: ThemeCatalog
    val tvInputs: TvInputs
    val updates: UpdateService
    val updateInstaller: UpdateInstaller
}
