package io.github.jameskrape.hearth.ui

import io.github.jameskrape.hearth.apps.LaunchResult
import io.github.jameskrape.hearth.system.TvInput
import io.github.jameskrape.hearth.system.TvInputs
import kotlinx.coroutines.flow.MutableStateFlow

/** An in-memory [TvInputs]: the test sets [inputs] and [result]; switches are recorded. */
class FakeTvInputs(initial: List<TvInput> = emptyList()) : TvInputs {
    override val inputs = MutableStateFlow(initial)
    var result: LaunchResult = LaunchResult.Launched
    val switched = mutableListOf<String>()
    var refreshes = 0

    override fun refresh() {
        refreshes++
    }

    override fun switchTo(id: String): LaunchResult {
        switched += id
        return result
    }
}
