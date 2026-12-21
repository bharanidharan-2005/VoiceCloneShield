package com.voxaegis.app.presentation.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.domain.model.AnalysisRecord
import com.voxaegis.app.domain.repository.AnalysisRecordRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SecurityHistoryUiState(
    val records: List<AnalysisRecord> = emptyList(),
    val selectedFilter: RiskLevel? = null,
    val searchQuery: String = "",
    val selectedDetail: AnalysisRecord? = null
)

@HiltViewModel
class SecurityHistoryViewModel @Inject constructor(
    private val repository: AnalysisRecordRepository
) : ViewModel() {

    private val _filter = MutableStateFlow<RiskLevel?>(null)
    private val _query = MutableStateFlow("")
    private val _detail = MutableStateFlow<AnalysisRecord?>(null)

    val uiState: StateFlow<SecurityHistoryUiState> = combine(
        repository.observeAllRecords(),
        _filter,
        _query,
        _detail
    ) { all, filter, query, detail ->
        val filtered = all.filter { rec ->
            val matchesFilter = filter == null || rec.riskLevel == filter
            val q = query.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                rec.fileName.lowercase().contains(q) ||
                rec.audioFormat.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
        SecurityHistoryUiState(
            records = filtered,
            selectedFilter = filter,
            searchQuery = query,
            selectedDetail = detail
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SecurityHistoryUiState()
    )

    fun setFilter(riskLevel: RiskLevel?) {
        _filter.value = riskLevel
    }

    fun setSearchQuery(query: String) {
        _query.value = query
    }

    fun loadRecordDetail(recordId: String) {
        viewModelScope.launch {
            _detail.value = repository.getRecordById(recordId)
        }
    }

    fun deleteRecord(recordId: String) {
        viewModelScope.launch {
            repository.deleteRecord(recordId)
            if (_detail.value?.id == recordId) _detail.value = null
        }
    }
}
