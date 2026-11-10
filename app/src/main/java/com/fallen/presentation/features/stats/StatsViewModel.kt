package com.fallen.presentation.features.stats

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fallen.core.errors.LearningException
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal sealed interface StatsLoad<out T> {
    data object Loading : StatsLoad<Nothing>
    data object Failed : StatsLoad<Nothing>
    data class Ready<T>(val value: T) : StatsLoad<T>
}

internal class StatsViewModel(private val store: StatsStore) : ViewModel() {
    var overview by mutableStateOf<StatsLoad<StatsOverview>>(StatsLoad.Loading)
        private set
    var chart by mutableStateOf<StatsLoad<List<ChartDay>>>(StatsLoad.Loading)
        private set
    var heatmap by mutableStateOf<StatsLoad<List<HeatmapDay>>>(StatsLoad.Loading)
        private set
    var dayActivity by mutableStateOf<StatsLoad<DayActivity?>>(StatsLoad.Loading)
        private set
    var selectedDay by mutableStateOf<LocalDate?>(null)
        private set
    private var dayJob: Job? = null
    private val endDay: LocalDate?
        get() = (overview as? StatsLoad.Ready)?.value?.asOfDay

    fun refresh() {
        overview = StatsLoad.Loading
        viewModelScope.launch {
            val result = load { store.overview() }
            overview = result
            if (result is StatsLoad.Ready) show(result.value)
        }
    }

    fun show(data: StatsOverview) {
        overview = StatsLoad.Ready(data)
        loadChart()
        loadHeatmap()
        selectDay(data.asOfDay)
    }

    fun loadChart() {
        val to = endDay ?: return
        chart = StatsLoad.Loading
        viewModelScope.launch { chart = load { store.chart(to) } }
    }

    fun loadHeatmap() {
        val to = endDay ?: return
        heatmap = StatsLoad.Loading
        viewModelScope.launch { heatmap = load { store.heatmap(to) } }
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
    } catch (_: LearningException) {
        StatsLoad.Failed
    }
}
