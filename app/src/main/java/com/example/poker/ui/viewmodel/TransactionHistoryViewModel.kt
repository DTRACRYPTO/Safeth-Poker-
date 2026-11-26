package com.example.poker.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.HbarSafethDirection
import com.example.data.HbarSafethTransactionEntity
import com.example.data.HbarSafethTxStatus
import com.example.data.PokerRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TransactionHistoryFilter(val label: String) {
    ALL("All"),
    DEPOSITS("Deposits"),
    WITHDRAWALS("Withdrawals"),
    COMPLETED("Completed"),
    PENDING("Pending"),
    FAILED("Failed"),
}

data class TransactionHistoryUiState(
    val transactions: List<HbarSafethTransactionEntity> = emptyList(),
    val selectedFilter: TransactionHistoryFilter = TransactionHistoryFilter.ALL,
    val totalCount: Int = 0,
    val pendingCount: Int = 0,
    val completedCount: Int = 0,
    val failedCount: Int = 0,
    val isLoaded: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionHistoryViewModel(
    private val repository: PokerRepository,
) : ViewModel() {

    private val selectedFilter = MutableStateFlow(TransactionHistoryFilter.ALL)

    private val filteredTransactions = selectedFilter.flatMapLatest { filter ->
        when (filter) {
            TransactionHistoryFilter.ALL -> repository.hbarSafethTransactions
            TransactionHistoryFilter.DEPOSITS ->
                repository.observeTransactionsByDirection(HbarSafethDirection.DEPOSIT)
            TransactionHistoryFilter.WITHDRAWALS ->
                repository.observeTransactionsByDirection(HbarSafethDirection.WITHDRAWAL)
            TransactionHistoryFilter.COMPLETED ->
                repository.observeTransactionsByStatus(HbarSafethTxStatus.CONFIRMED)
            TransactionHistoryFilter.PENDING ->
                repository.observeTransactionsByStatus(HbarSafethTxStatus.PENDING)
            TransactionHistoryFilter.FAILED ->
                repository.observeTransactionsByStatus(HbarSafethTxStatus.FAILED)
        }
    }

    val uiState: StateFlow<TransactionHistoryUiState> = combine(
        filteredTransactions,
        repository.hbarSafethTransactions,
        selectedFilter,
    ) { filtered, allRows, filter ->
        TransactionHistoryUiState(
            transactions = filtered,
            selectedFilter = filter,
            totalCount = allRows.size,
            pendingCount = allRows.count { it.status == HbarSafethTxStatus.PENDING.name },
            completedCount = allRows.count { it.status == HbarSafethTxStatus.CONFIRMED.name },
            failedCount = allRows.count { it.status == HbarSafethTxStatus.FAILED.name },
            isLoaded = true,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TransactionHistoryUiState(),
    )

    fun selectFilter(filter: TransactionHistoryFilter) {
        selectedFilter.value = filter
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearConversionHistory()
        }
    }

    class Factory(
        private val repository: PokerRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TransactionHistoryViewModel(repository) as T
        }
    }
}
