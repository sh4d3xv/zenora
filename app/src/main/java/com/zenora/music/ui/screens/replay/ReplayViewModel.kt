package com.zenora.music.ui.screens.replay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zenora.music.data.repository.MusicRepository
import com.zenora.music.domain.replay.ReplayPeriod
import com.zenora.music.domain.replay.ReplaySummary
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class ReplayViewModel @Inject constructor(
    private val musicRepository: MusicRepository
) : ViewModel() {

    private val _period = MutableStateFlow(ReplayPeriod.THIS_YEAR)
    val period: StateFlow<ReplayPeriod> = _period.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val summary: StateFlow<ReplaySummary> = _period
        .flatMapLatest { period -> musicRepository.replay(period) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReplaySummary())

    fun selectPeriod(period: ReplayPeriod) {
        if (_period.value != period) _period.value = period
    }
}
