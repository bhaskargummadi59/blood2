package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BloodRequest
import com.example.data.BloodType
import com.example.data.DonorPublic
import com.example.data.NewRequestDraft
import com.example.data.PulseDropRepository
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.friendlyErrorMessage
import com.example.data.unwrapFirestoreErrorOrRethrow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PulseDropViewModel(
    private val repository: PulseDropRepository,
    val currentUserId: String,
) : ViewModel() {

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreErrorOrRethrow()
                Log.w(TAG, "Error observing profile", root)
                emit(UiState.Error(root.friendlyErrorMessage("Unable to load profile.")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val activeRequestsState: StateFlow<UiState<List<BloodRequest>>> =
        repository.observeActiveRequests(currentUserId)
            .map<List<BloodRequest>, UiState<List<BloodRequest>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreErrorOrRethrow()
                Log.w(TAG, "Error observing active requests", root)
                emit(UiState.Error(root.friendlyErrorMessage("Unable to load live requests.")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val myRequestsState: StateFlow<UiState<List<BloodRequest>>> =
        repository.observeMyRequests(currentUserId)
            .map<List<BloodRequest>, UiState<List<BloodRequest>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreErrorOrRethrow()
                Log.w(TAG, "Error observing my requests", root)
                emit(UiState.Error(root.friendlyErrorMessage("Unable to load your requests.")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val myPledgedRequestsState: StateFlow<UiState<List<BloodRequest>>> =
        repository.observeMyPledgedRequests(currentUserId)
            .map<List<BloodRequest>, UiState<List<BloodRequest>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreErrorOrRethrow()
                Log.w(TAG, "Error observing pledged requests", root)
                emit(UiState.Error(root.friendlyErrorMessage("Unable to load your pledges.")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val donorsState: StateFlow<UiState<List<DonorPublic>>> =
        repository.observeAvailableDonors(currentUserId)
            .map<List<DonorPublic>, UiState<List<DonorPublic>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreErrorOrRethrow()
                Log.w(TAG, "Error observing available donors", root)
                emit(UiState.Error(root.friendlyErrorMessage("Unable to load donors.")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    fun consumeFeedback() {
        _feedbackMessage.value = null
    }

    fun saveProfile(
        existing: UserProfile?,
        displayName: String,
        bloodType: BloodType,
        city: String,
        phone: String,
        available: Boolean,
        onSaved: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveProfile(
                existing = existing,
                displayName = displayName,
                bloodType = bloodType,
                city = city,
                phone = phone,
                available = available,
            )
            _isSaving.value = false
            result.onSuccess {
                _feedbackMessage.value = "Profile updated"
                onSaved()
            }.onFailure { err ->
                _feedbackMessage.value = err.friendlyErrorMessage("Could not save profile.")
            }
        }
    }

    fun toggleAvailability(nextAvailable: Boolean) {
        viewModelScope.launch {
            val result = repository.toggleAvailability(nextAvailable)
            result.onSuccess {
                _feedbackMessage.value = if (nextAvailable) {
                    "You're now visible as an available donor"
                } else {
                    "Availability paused"
                }
            }.onFailure { err ->
                _feedbackMessage.value = err.friendlyErrorMessage("Could not update availability.")
            }
        }
    }

    fun createBloodRequest(
        profile: UserProfile,
        draft: NewRequestDraft,
        onCreated: (String) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.createRequest(profile, draft)
            _isSaving.value = false
            result.onSuccess { newId ->
                _feedbackMessage.value = "Live request broadcast to nearby donors"
                onCreated(newId)
            }.onFailure { err ->
                _feedbackMessage.value = err.friendlyErrorMessage("Could not post request.")
            }
        }
    }

    private companion object {
        const val TAG = "PulseDropVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
