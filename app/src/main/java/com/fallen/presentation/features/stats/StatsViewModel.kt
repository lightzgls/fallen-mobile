package com.fallen.presentation.features.stats

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fallen.domain.model.ChartDay
import com.fallen.domain.model.DayActivity
import com.fallen.domain.model.HeatmapDay
import com.fallen.domain.model.Overview
import com.fallen.domain.port.StatsRepository
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal sealed interface StatsLoad<out T> {
    data object Loading : StatsLoad<Nothing>
    data object Failed : StatsLoad<Nothing>
    data class Ready<T>(val value: T) : StatsLoad<T>
}

internal class StatsViewModel(private val store: StatsRepository) : ViewModel() {
    var overview by mutableStateOf<StatsLoad<Overview>>(StatsLoad.Loading)
        private set
    private var overviewJob: Job? = null
    var chart by mutableStateOf<StatsLoad<List<ChartDay>>>(StatsLoad.Loading)
        private set
    var heatmap by mutableStateOf<StatsLoad<List<HeatmapDay>>>(StatsLoad.Loading)
        private set
    var dayActivity by mutableStateOf<StatsLoad<DayActivity?>>(StatsLoad.Loading)
        private set
    var selectedDay by mutableStateOf<LocalDate?>(null)
        private set
    private var dayJob: Job? = null
    private var chartJob: Job? = null
    private var heatmapJob: Job? = null
    private var endDay: LocalDate? = null

    fun show(day: LocalDate) {
        endDay = day
        loadOverview()
        loadChart()
        loadHeatmap()
        selectDay(day)
    }

    fun loadOverview() {
        overviewJob?.cancel()
        overview = StatsLoad.Loading
        overviewJob = viewModelScope.launch { overview = load { store.overview() } }
    }

    fun loadChart() {
        val to = endDay ?: return
        chartJob?.cancel()
        chart = StatsLoad.Loading
        chartJob = viewModelScope.launch { chart = load { store.chart(to) } }
    }

    fun loadHeatmap() {
        val to = endDay ?: return
        heatmapJob?.cancel()
        heatmap = StatsLoad.Loading
        heatmapJob = viewModelScope.launch { heatmap = load { store.heatmap(to) } }
    }

    fun selectDay(date: LocalDate) {
        val to = endDay ?: return
        if (date < to.minusDays(364) || date > to) return
        dayJob?.cancel()
        selectedDay = date
        dayActivity = StatsLoad.Loading
        dayJob = viewModelScope.launch { dayActivity = load { store.day(date) } }
    }

    private suspend fun <T> load(action: suspend () -> T): StatsLoad<T> = try {
        StatsLoad.Ready(action())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        StatsLoad.Failed
    }
}
