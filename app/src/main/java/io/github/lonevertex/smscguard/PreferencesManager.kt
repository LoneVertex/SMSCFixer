package io.github.lonevertex.smscguard

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

class PreferencesManager(context: Context) {
    private val appContext: Context = context.applicationContext ?: context
    companion object {
        const val PREFS_NAME = "smscguard_prefs"

        @Volatile
        private var sharedService: XposedService? = null

        private val listenerRegistered = AtomicBoolean(false)

        private val _isLsposedBound = MutableStateFlow(false)
        val isLsposedBound: StateFlow<Boolean> = _isLsposedBound.asStateFlow()

        private val _frameworkInfo = MutableStateFlow<String?>(null)
        val frameworkInfo: StateFlow<String?> = _frameworkInfo.asStateFlow()

        @Volatile
        private var activeInstance: PreferencesManager? = null

        private val serviceListener = object : XposedServiceHelper.OnServiceListener {
            override fun onServiceBind(service: XposedService) {
                sharedService = service
                _isLsposedBound.value = true
                _frameworkInfo.value = runCatching {
                    "${service.frameworkName} ${service.frameworkVersion} (${service.frameworkVersionCode})"
                }.getOrNull()
                activeInstance?.let { it.syncToRemote(it.openPreferences()) }
            }

            override fun onServiceDied(service: XposedService) {
                sharedService = null
                _isLsposedBound.value = false
                _frameworkInfo.value = null
            }
        }

        internal fun updateFrameworkStatusForTesting(bound: Boolean, info: String? = null) {
            _isLsposedBound.value = bound
            _frameworkInfo.value = if (bound) info else null
        }
    }

    init {
        activeInstance = this
        if (listenerRegistered.compareAndSet(false, true)) {
            XposedServiceHelper.registerListener(serviceListener)
        }
        if (sharedService != null) {
            _isLsposedBound.value = true
            syncToRemote(openPreferences())
        }
    }

    val isLsposedBound: StateFlow<Boolean>
        get() = PreferencesManager.isLsposedBound

    val frameworkInfo: StateFlow<String?>
        get() = PreferencesManager.frameworkInfo

    fun openPreferences(): SharedPreferences {
        return appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun ensureSchemaVersion(prefs: SharedPreferences) {
        if (prefs.getInt(SmscConfigSchema.KEY_SCHEMA_VERSION, 0) >= SmscConfigSchema.CURRENT_VERSION) {
            return
        }
        val normalizedPrimary = SmscConfigSchema.normalizeSmscOrDefault(
            prefs.getString(SmscConfigSchema.KEY_PRIMARY_SMSC, SmscGuardModule.DEFAULT_SMSC_PRIMARY),
            SmscGuardModule.DEFAULT_SMSC_PRIMARY
        )
        val normalizedSecondary = SmscConfigSchema.normalizeSmscOrDefault(
            prefs.getString(SmscConfigSchema.KEY_SECONDARY_SMSC, SmscGuardModule.DEFAULT_SMSC_SECONDARY),
            SmscGuardModule.DEFAULT_SMSC_SECONDARY
        )
        val normalizedTargets = SmscConfigSchema.normalizeTargetPackagesCsv(
            prefs.getString(
                SmscConfigSchema.KEY_TARGET_PACKAGES_CSV,
                SmscConfigSchema.DEFAULT_TARGET_PACKAGES_CSV
            )
        )
        prefs.edit()
            .putInt(SmscConfigSchema.KEY_SCHEMA_VERSION, SmscConfigSchema.CURRENT_VERSION)
            .putString(SmscConfigSchema.KEY_PRIMARY_SMSC, normalizedPrimary)
            .putString(SmscConfigSchema.KEY_SECONDARY_SMSC, normalizedSecondary)
            .putString(SmscConfigSchema.KEY_TARGET_PACKAGES_CSV, normalizedTargets)
            .apply()
        syncToRemote(prefs)
    }

    fun syncToRemote(prefs: SharedPreferences): Boolean {
        val service = sharedService
        if (service == null) {
            return false
        }
        return runCatching {
            val remote = service.getRemotePreferences(PREFS_NAME)
            val localEntries = prefs.all
            remote.edit {
                remote.all.keys.filterNot { localEntries.containsKey(it) }.forEach { remove(it) }
                localEntries.forEach { (key, value) ->
                    when (value) {
                        is Boolean -> putBoolean(key, value)
                        is Int -> putInt(key, value)
                        is Long -> putLong(key, value)
                        is Float -> putFloat(key, value)
                        is String -> putString(key, value)
                        else -> remove(key)
                    }
                }
            }
            true
        }.getOrDefault(false)
    }

    fun saveSettings(
        primarySmsc: String,
        secondarySmsc: String,
        targetsCsv: String,
        diagnosticsEnabled: Boolean
    ): Boolean {
        val prefs = openPreferences()
        val stored = prefs.edit()
            .putInt(SmscConfigSchema.KEY_SCHEMA_VERSION, SmscConfigSchema.CURRENT_VERSION)
            .putString(SmscConfigSchema.KEY_PRIMARY_SMSC, primarySmsc.trim())
            .putString(SmscConfigSchema.KEY_SECONDARY_SMSC, secondarySmsc.trim())
            .putString(SmscConfigSchema.KEY_TARGET_PACKAGES_CSV, targetsCsv)
            .putBoolean(SmscConfigSchema.KEY_DIAGNOSTICS_ENABLED, diagnosticsEnabled)
            .commit()
        if (stored) {
            syncToRemote(prefs)
        }
        return stored
    }
}
