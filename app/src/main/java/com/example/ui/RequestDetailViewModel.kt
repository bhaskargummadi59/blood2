package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BloodRequest
import com.example.data.CoordinationMessage
import com.example.data.DonorPledge
import com.example.data.PledgeStatus
import com.example.data.PulseDropRepository
import com.example.data.RequestStatus
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.friendlyErrorMessage
import com.example.data.unwrapFirestoreErrorOrRethrow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class RequestDetailViewModel(
    private val repository: PulseDropRepository,
    val currentUserId: String,
    val requestId: String,
) : ViewModel() {

    val requestState: StateFlow<UiState<BloodRequest?>> =
        repository.observeRequest(currentUserId, requestId)
            .map<BloodRequest?, UiState<BloodRequest?>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreErrorOrRethrow()
                Log.w(TAG, "Error observing request $requestId", root)
                emit(UiState.Error(root.friendlyErrorMessage("Unable to load request.")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val pledgesState: StateFlow<UiState<List<DonorPledge>>> =
        requestState.flatMapLatest { state ->
            val req = (state as? UiState.Success)?.data
                ?: return@flatMapLatest flowOf<UiState<List<DonorPledge>>>(
                    if (state is UiState.Error) UiState.Error(state.message) else UiState.Loading
                )
            if (req.requesterId == currentUserId) {
                repository.observePledgesForRequester(currentUserId, requestId)
                    .map<List<DonorPledge>, UiState<List<DonorPledge>>> { UiState.Success(it) }
            } else {
                repository.observeOwnPledge(currentUserId, requestId)
                    .map<DonorPledge?, UiState<List<DonorPledge>>> { pledge ->
                        UiState.Success(listOfNotNull(pledge))
                    }
            }
        }
            .catch { error ->
                val root = error.unwrapFirestoreErrorOrRethrow()
                Log.w(TAG, "Error observing pledges for $requestId", root)
                emit(UiState.Error(root.friendlyErrorMessage("Unable to load pledges.")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    private val _selectedDonorId = MutableStateFlow<String?>(null)
    val selectedDonorId: StateFlow<String?> = _selectedDonorId.asStateFlow()

    val messagesState: StateFlow<UiState<List<CoordinationMessage>>> =
        combine(requestState, pledgesState, _selectedDonorId) { reqUi, pledgesUi, chosenId ->
            val req = (reqUi as? UiState.Success)?.data
            val pledges = (pledgesUi as? UiState.Success)?.data.orEmpty()
            val targetDonorId = when {
                req == null -> null
                req.requesterId == currentUserId -> chosenId ?: pledges.firstOrNull()?.donorId
                pledges.any { it.donorId == currentUserId } -> currentUserId
                else -> null
            }
            targetDonorId
        }.flatMapLatest { donorId ->
            if (donorId.isNullOrBlank()) {
                flowOf<UiState<List<CoordinationMessage>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(currentUserId, requestId, donorId)
                    .map<List<CoordinationMessage>, UiState<List<CoordinationMessage>>> {
                        UiState.Success(it)
                    }
            }
        }
            .catch { error ->
                val root = error.unwrapFirestoreErrorOrRethrow()
                Log.w(TAG, "Error observing messages for $requestId", root)
                emit(UiState.Error(root.friendlyErrorMessage("Unable to load messages.")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Success(emptyList()),
            )

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    fun selectDonorThread(donorId: String) {
        _selectedDonorId.value = donorId
    }

    fun consumeFeedback() {
        _feedbackMessage.value = null
    }

    fun pledge(request: BloodRequest, profile: UserProfile, etaLabel: String, note: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.pledgeToRequest(request, profile, etaLabel, note)
            _isBusy.value = false
            result.onSuccess {
                _selectedDonorId.value = currentUserId
                _feedbackMessage.value = "Thank you! The patient has been notified."
            }.onFailure { err ->
                _feedbackMessage.value = err.friendlyErrorMessage("Could not submit pledge.")
            }
        }
    }

    fun withdraw(request: BloodRequest) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.withdrawPledge(request)
            _isBusy.value = false
            result.onSuccess {
                _feedbackMessage.value = "Pledge withdrawn."
            }.onFailure { err ->
                _feedbackMessage.value = err.friendlyErrorMessage("Could not withdraw pledge.")
            }
        }
    }

    fun updateMyPledgeStatus(status: PledgeStatus, etaLabel: String? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updatePledgeStatus(requestId, status, etaLabel)
            _isBusy.value = false
            result.onSuccess {
                _feedbackMessage.value = "Status updated to ${status.label}"
            }.onFailure { err ->
                _feedbackMessage.value = err.friendlyErrorMessage("Could not update status.")
            }
        }
    }

    fun confirmDonation(request: BloodRequest, pledge: DonorPledge) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.confirmDonationReceived(request, pledge)
            _isBusy.value = false
            result.onSuccess {
                _feedbackMessage.value = "Donation confirmed! Thank you for updating."
            }.onFailure { err ->
                _feedbackMessage.value = err.friendlyErrorMessage("Could not confirm donation.")
            }
        }
    }

    fun closeRequest(status: RequestStatus) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.closeRequest(requestId, status)
            _isBusy.value = false
            result.onSuccess {
                _feedbackMessage.value = "Request marked ${status.label.lowercase()}."
            }.onFailure { err ->
                _feedbackMessage.value = err.friendlyErrorMessage("Could not close request.")
            }
        }
    }

    fun sendMessage(
        request: BloodRequest,
        donorId: String,
        senderName: String,
        text: String,
        onSent: () -> Unit,
    ) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val result = repository.sendMessage(
                requestId = request.id,
                requesterId = request.requesterId,
                donorId = donorId,
                senderName = senderName,
                text = text,
            )
            result.onSuccess { onSent() }
                .onFailure { err ->
                    _feedbackMessage.value = err.friendlyErrorMessage("Could not send message.")
                }
        }
    }

    private companion object {
        const val TAG = "RequestDetailVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
