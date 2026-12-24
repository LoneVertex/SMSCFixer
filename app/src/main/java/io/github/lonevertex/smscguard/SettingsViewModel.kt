package io.github.lonevertex.smscguard

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class UiStatus {
    data class ResourceMessage(
        @StringRes val resId: Int,
        val formatArgs: List<Any> = emptyList(),
        val isError: Boolean = false
    ) : UiStatus()
    data class TextMessage(val message: String, val isError: Boolean = false) : UiStatus()
}

data class SettingsUiState(
    val primarySmsc: String = SmscGuardModule.DEFAULT_SMSC_PRIMARY,
    val isPrimaryValid: Boolean = true,
    val secondarySmsc: String = SmscGuardModule.DEFAULT_SMSC_SECONDARY,
    val isSecondaryValid: Boolean = true,
    val targetPackages: Set<String> = SmscConfigSchema.defaultTargetPackages(),
    val customPackageInput: String = "",
    val isCustomPackageValid: Boolean = true,
    val isDefaultScopeActive: Boolean = true,
    val diagnosticsEnabled: Boolean = false,
    val lsposedManagedPreferences: Boolean = false,
    val isLsposedBound: Boolean = false,
    val frameworkInfo: String? = null,
    val isSaving: Boolean = false,
    val status: UiStatus? = null,
    val sanitizedRoutingDecision: String? = null,
    val simulationStep: Int = 0,
    val appVersion: String = "v2.2.0",
    val isReady: Boolean = true
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesManager = PreferencesManager(application)
    private val prefs = preferencesManager.openPreferences()

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    companion object {
        val DEFAULT_PACKAGES: Set<String> = SmscConfigSchema.defaultTargetPackages()
        const val DEFAULT_PRIMARY = SmscGuardModule.DEFAULT_SMSC_PRIMARY
        const val DEFAULT_SECONDARY = SmscGuardModule.DEFAULT_SMSC_SECONDARY
    }

    init {
        preferencesManager.ensureSchemaVersion(prefs)
        loadInitialPreferences()
        observeFrameworkTelemetry()
    }

    private fun observeFrameworkTelemetry() {
        viewModelScope.launch {
            PreferencesManager.isLsposedBound.collect { bound ->
                _uiState.update { it.copy(isLsposedBound = bound, lsposedManagedPreferences = bound) }
            }
        }
        viewModelScope.launch {
            PreferencesManager.frameworkInfo.collect { info ->
                _uiState.update { it.copy(frameworkInfo = info) }
            }
        }
    }

    private fun loadInitialPreferences() {
        val primary = prefs.getString(SmscConfigSchema.KEY_PRIMARY_SMSC, DEFAULT_PRIMARY) ?: DEFAULT_PRIMARY
        val secondary = prefs.getString(SmscConfigSchema.KEY_SECONDARY_SMSC, DEFAULT_SECONDARY) ?: DEFAULT_SECONDARY
        val targetsCsv = prefs.getString(
            SmscConfigSchema.KEY_TARGET_PACKAGES_CSV,
            SmscConfigSchema.DEFAULT_TARGET_PACKAGES_CSV
        ) ?: SmscConfigSchema.DEFAULT_TARGET_PACKAGES_CSV
        val diagnostics = prefs.getBoolean(SmscConfigSchema.KEY_DIAGNOSTICS_ENABLED, false)

        val parsedPackages = SmscConfigSchema.parseAndNormalizeTargetPackages(targetsCsv)
        val isDefaultScope = parsedPackages == DEFAULT_PACKAGES

        val resolvedVersion = runCatching {
            val app = getApplication<Application>()
            val info = app.packageManager.getPackageInfo(app.packageName, 0)
            info.versionName?.let { if (it.startsWith("v")) it else "v$it" }
        }.getOrNull() ?: "v2.2.0"

        _uiState.update { state ->
            state.copy(
                appVersion = resolvedVersion,
                primarySmsc = primary,
                isPrimaryValid = SmscConfigSchema.isStrictE164(primary),
                secondarySmsc = secondary,
                isSecondaryValid = SmscConfigSchema.isStrictE164(secondary),
                targetPackages = parsedPackages,
                isDefaultScopeActive = isDefaultScope,
                diagnosticsEnabled = diagnostics,
                lsposedManagedPreferences = preferencesManager.isLsposedBound.value,
                isLsposedBound = PreferencesManager.isLsposedBound.value,
                frameworkInfo = PreferencesManager.frameworkInfo.value,
                status = UiStatus.ResourceMessage(R.string.settings_status_initial, isError = false)
            )
        }
    }

    fun onPrimarySmscChanged(value: String) {
        _uiState.update { it.copy(primarySmsc = value, isPrimaryValid = SmscConfigSchema.isStrictE164(value)) }
    }

    fun onSecondarySmscChanged(value: String) {
        _uiState.update { it.copy(secondarySmsc = value, isSecondaryValid = SmscConfigSchema.isStrictE164(value)) }
    }

    fun resetPrimaryToDefault() {
        _uiState.update {
            it.copy(
                primarySmsc = DEFAULT_PRIMARY,
                isPrimaryValid = true,
                status = UiStatus.ResourceMessage(
                    R.string.status_slot0_reset,
                    listOf(DEFAULT_PRIMARY)
                )
            )
        }
    }

    fun resetSecondaryToDefault() {
        _uiState.update {
            it.copy(
                secondarySmsc = DEFAULT_SECONDARY,
                isSecondaryValid = true,
                status = UiStatus.ResourceMessage(
                    R.string.status_slot1_reset,
                    listOf(DEFAULT_SECONDARY)
                )
            )
        }
    }

    fun onCustomPackageInputChanged(value: String) {
        val trimmed = value.trim()
        val isValid = trimmed.isEmpty() || SmscConfigSchema.isTargetPackagesCsvAcceptable(trimmed)
        _uiState.update {
            it.copy(customPackageInput = value, isCustomPackageValid = isValid)
        }
    }

    fun addCustomPackage() {
        val input = _uiState.value.customPackageInput.trim()
        if (input.isEmpty() || !SmscConfigSchema.isTargetPackagesCsvAcceptable(input)) {
            _uiState.update {
                it.copy(
                    isCustomPackageValid = false,
                    status = UiStatus.ResourceMessage(R.string.settings_validation_invalid_packages, isError = true)
                )
            }
            return
        }

        val parsedNew = SmscConfigSchema.parsePackages(input)
        val updated = LinkedHashSet(_uiState.value.targetPackages).apply { addAll(parsedNew) }
        val displayAdded = parsedNew.joinToString(",")
        _uiState.update {
            it.copy(
                targetPackages = updated,
                customPackageInput = "",
                isCustomPackageValid = true,
                isDefaultScopeActive = updated == DEFAULT_PACKAGES,
                status = UiStatus.ResourceMessage(R.string.status_package_added, listOf(displayAdded))
            )
        }
    }

    fun toggleTargetPackage(pkg: String) {
        val current = _uiState.value.targetPackages
        val updated = if (current.contains(pkg)) {
            if (current.size == 1) {
                // Prevent empty scope: fall back to default
                DEFAULT_PACKAGES
            } else {
                current - pkg
            }
        } else {
            current + pkg
        }

        _uiState.update {
            it.copy(
                targetPackages = updated,
                isDefaultScopeActive = updated == DEFAULT_PACKAGES
            )
        }
    }

    fun onDiagnosticsChanged(enabled: Boolean) {
        _uiState.update { it.copy(diagnosticsEnabled = enabled) }
    }

    fun saveSettings() {
        val state = _uiState.value
        if (!SmscConfigSchema.isStrictE164(state.primarySmsc) || !SmscConfigSchema.isStrictE164(state.secondarySmsc)) {
            _uiState.update {
                it.copy(
                    isPrimaryValid = SmscConfigSchema.isStrictE164(state.primarySmsc),
                    isSecondaryValid = SmscConfigSchema.isStrictE164(state.secondarySmsc),
                    status = UiStatus.ResourceMessage(R.string.settings_validation_invalid_smsc, isError = true)
                )
            }
            return
        }

        val targetsCsv = state.targetPackages.joinToString(",")
        if (!SmscConfigSchema.isTargetPackagesCsvAcceptable(targetsCsv)) {
            _uiState.update {
                it.copy(
                    status = UiStatus.ResourceMessage(R.string.settings_validation_invalid_packages, isError = true)
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isSaving = true,
                status = UiStatus.ResourceMessage(R.string.settings_saving)
            )
        }

        viewModelScope.launch {
            val stored = withContext(Dispatchers.IO) {
                preferencesManager.saveSettings(
                    primarySmsc = state.primarySmsc,
                    secondarySmsc = state.secondarySmsc,
                    targetsCsv = targetsCsv,
                    diagnosticsEnabled = state.diagnosticsEnabled
                )
            }

            _uiState.update {
                it.copy(
                    isSaving = false,
                    status = if (stored) {
                        UiStatus.ResourceMessage(R.string.settings_saved_reboot, isError = false)
                    } else {
                        UiStatus.ResourceMessage(R.string.settings_save_failed, isError = true)
                    }
                )
            }
        }
    }

    fun runSelfCheck() {
        val schemaVersion = prefs.getInt(SmscConfigSchema.KEY_SCHEMA_VERSION, 0)
        val primary = prefs.getString(SmscConfigSchema.KEY_PRIMARY_SMSC, "") ?: ""
        val secondary = prefs.getString(SmscConfigSchema.KEY_SECONDARY_SMSC, "") ?: ""
        val targetsCsv = prefs.getString(SmscConfigSchema.KEY_TARGET_PACKAGES_CSV, "") ?: ""

        val schemaOk = schemaVersion >= SmscConfigSchema.CURRENT_VERSION
        val smscOk = SmscConfigSchema.isStrictE164(primary) && SmscConfigSchema.isStrictE164(secondary)
        val packagesOk = SmscConfigSchema.isTargetPackagesCsvAcceptable(targetsCsv)
        val parsedTargets = SmscConfigSchema.parseAndNormalizeTargetPackages(targetsCsv)
        val targetScopeOk = parsedTargets.isNotEmpty()

        val isPassing = schemaOk && smscOk && packagesOk && targetScopeOk
        _uiState.update {
            it.copy(
                status = if (isPassing) {
                    UiStatus.ResourceMessage(R.string.settings_self_check_ok, isError = false)
                } else {
                    UiStatus.ResourceMessage(R.string.settings_self_check_failed, isError = true)
                }
            )
        }
    }

    fun triggerSanitizedRoutingTest() {
        val step = (_uiState.value.simulationStep + 1) % 3
        val simulatedConfig: SmscSelectionConfig = SmscRuntimeConfig.buildConfig(
            _uiState.value.primarySmsc,
            _uiState.value.secondarySmsc,
            _uiState.value.targetPackages,
            SmscConfigSchema.CURRENT_VERSION
        )

        val decision = when (step) {
            0 -> {
                val result = SmscSelector.selectSmscDetailed(0, "60202", "Vodafone Egypt", simulatedConfig)
                val outcome = if (result.replacementAuthorized) "REPLACED" else "PRESERVED"
                "Simulated Send: Slot 0 (Vodafone EG) -> reason=${result.reason} [$outcome]"
            }
            1 -> {
                val result = SmscSelector.selectSmscDetailed(1, "60201", "Orange Egypt", simulatedConfig)
                val outcome = if (result.replacementAuthorized) "REPLACED" else "PRESERVED"
                "Simulated Send: Slot 1 (Orange EG) -> reason=${result.reason} [$outcome]"
            }
            else -> {
                val result = SmscSelector.selectSmscDetailed(-1, "", "", simulatedConfig)
                val outcome = if (result.replacementAuthorized) "REPLACED" else "PRESERVED"
                "Simulated Send: Unknown Signals -> reason=${result.reason} [$outcome]"
            }
        }

        _uiState.update {
            it.copy(
                simulationStep = step,
                sanitizedRoutingDecision = decision,
                status = UiStatus.ResourceMessage(R.string.status_routing_verified, listOf(decision))
            )
        }
    }

    fun dismissStatus() {
        _uiState.update { it.copy(status = null) }
    }
}
