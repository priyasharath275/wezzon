package com.umn.wezzon.ui.payment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.umn.wezzon.data.PaymentCardsRepository
import com.umn.wezzon.data.SavedCard
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PaymentUiState(
    val cards: List<SavedCard> = emptyList(),
    val selectedCardId: String? = null
)

sealed interface PaymentUiEvent {
    data class Message(val text: String) : PaymentUiEvent
}

class PaymentViewModel(
    private val repo: PaymentCardsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PaymentUiState())
    val uiState: StateFlow<PaymentUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<PaymentUiEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<PaymentUiEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            // Keep state always in sync with DataStore
            repo.cards.collect { cards ->
                val selected = repo.selectedCardId
                // selectedCardId is a Flow, so we collect it separately below
                _uiState.value = _uiState.value.copy(cards = cards)
            }
        }

        viewModelScope.launch {
            repo.selectedCardId.collect { selectedId ->
                _uiState.value = _uiState.value.copy(selectedCardId = selectedId)
            }
        }
    }

    fun selectCard(cardId: String) {
        viewModelScope.launch { repo.selectCard(cardId) }
    }

    fun removeCard(cardId: String) {
        viewModelScope.launch {
            repo.removeCard(cardId)
            _events.tryEmit(PaymentUiEvent.Message("Card removed"))
        }
    }

    fun addCard(
        fullNumberDigits: String,
        holderName: String,
        expMonth: Int,
        expYear: Int,
        cvvDigits: String,
        zipDigits: String // ✅ NEW
    ) {
        viewModelScope.launch {
            val r = validateLocal(fullNumberDigits, holderName, expMonth, expYear, cvvDigits, zipDigits)
            if (r != null) {
                _events.tryEmit(PaymentUiEvent.Message(r))
                return@launch
            }

            val result = repo.addCard(
                fullNumberDigits = fullNumberDigits,
                holderName = holderName,
                expMonth = expMonth,
                expYear = expYear,
                zipDigits = zipDigits // ✅ NEW
            )

            if (result.isSuccess) {
                _events.tryEmit(PaymentUiEvent.Message("Card added"))
            } else {
                _events.tryEmit(
                    PaymentUiEvent.Message(result.exceptionOrNull()?.message ?: "Failed to add card")
                )
            }
        }
    }

    private fun validateLocal(
        numberDigits: String,
        holder: String,
        expMonth: Int,
        expYear: Int,
        cvv: String,
        zipDigits: String // ✅ NEW
    ): String? {
        if (numberDigits.length !in 13..19) return "Card number must be 13–19 digits"
        if (holder.isBlank()) return "Name on card is required"
        if (expMonth !in 1..12) return "Expiration month must be 01–12"
        if (expYear < 2024) return "Expiration year looks invalid"
        if (cvv.length !in 3..4) return "CVV must be 3–4 digits"
        if (zipDigits.length != 5 && zipDigits.length != 9) return "ZIP must be 5 or 9 digits"
        return null
    }


    private fun validateLocal(
        numberDigits: String,
        holder: String,
        expMonth: Int,
        expYear: Int,
        cvv: String
    ): String? {
        if (numberDigits.length !in 13..19) return "Card number must be 13–19 digits"
        if (holder.isBlank()) return "Name on card is required"
        if (expMonth !in 1..12) return "Expiration month must be 01–12"
        if (expYear < 2024) return "Expiration year looks invalid"
        if (cvv.length !in 3..4) return "CVV must be 3–4 digits"
        return null
    }
}

class PaymentViewModelFactory(
    private val repo: PaymentCardsRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PaymentViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return PaymentViewModel(repo) as T
        }
        error("Unknown ViewModel class")
    }
}
