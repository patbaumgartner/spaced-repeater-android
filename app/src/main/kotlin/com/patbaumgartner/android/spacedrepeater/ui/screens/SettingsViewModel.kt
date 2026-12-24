package com.patbaumgartner.android.spacedrepeater.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.patbaumgartner.android.spacedrepeater.data.repository.AppPreferencesRepository
import com.patbaumgartner.android.spacedrepeater.data.repository.CardRepository
import com.patbaumgartner.android.spacedrepeater.data.repository.StudyLimits
import com.patbaumgartner.android.spacedrepeater.data.repository.StudyLimitsRepository
import com.patbaumgartner.android.spacedrepeater.service.ReviewReminderService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    /** Maximum NEW cards introduced per day; 0 = unlimited. */
    val newPerDay: Int = StudyLimitsRepository.DEFAULT_NEW_PER_DAY,
    val remindersEnabled: Boolean = true,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val studyLimitsRepository: StudyLimitsRepository,
    private val appPreferencesRepository: AppPreferencesRepository,
    private val reminderService: ReviewReminderService,
    private val cardRepository: CardRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            newPerDay = studyLimitsRepository.limits.newPerDay,
            remindersEnabled = appPreferencesRepository.remindersEnabled(),
        ),
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    /** Persists the daily new-card limit; 0 disables the cap. */
    fun setNewPerDay(value: Int) {
        val coerced = value.coerceAtLeast(0)
        studyLimitsRepository.updateLimits(StudyLimits(newPerDay = coerced))
        _uiState.value = _uiState.value.copy(newPerDay = coerced)
    }

    fun setRemindersEnabled(enabled: Boolean) {
        appPreferencesRepository.updateRemindersEnabled(enabled)
        if (enabled) {
            // Schedule reminder on enable using the same logic as session end (UC-07).
            viewModelScope.launch {
                val nextDue = cardRepository.nextDueAfter(now = System.currentTimeMillis())
                when (reminderDecision(appPreferencesRepository.remindersEnabled(), nextDue)) {
                    ReminderDecision.SCHEDULE -> reminderService.scheduleNext(nextDue!!)
                    ReminderDecision.CANCEL -> reminderService.cancel()
                }
            }
        } else {
            // Opt-out takes effect immediately: drop any pending reminder (UC-07).
            // The worker also re-checks the pref, so this is defense in depth.
            reminderService.cancel()
        }
        _uiState.value = _uiState.value.copy(remindersEnabled = enabled)
    }
}
