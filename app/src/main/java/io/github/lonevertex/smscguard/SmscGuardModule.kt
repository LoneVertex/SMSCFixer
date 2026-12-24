package io.github.lonevertex.smscguard

import android.content.SharedPreferences
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.HotReloadedParam
import io.github.libxposed.api.XposedModuleInterface.HotReloadingParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

class SmscGuardModule : XposedModule() {

    companion object {
        private const val TAG = "SmscGuard"
        const val DEFAULT_SMSC_PRIMARY = "+20105996500" // Vodafone Egypt
        const val DEFAULT_SMSC_SECONDARY = "+20122000020" // Orange Egypt
        const val PREFS_NAME = "smscguard_prefs"
        private const val PRESERVED_DECISION_LOG_THROTTLE_MS = 30_000L

        private val HOOKED_SCOPES = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
        private val LOGGER = DiagnosticLogger(TAG)
        private val CONFIGURATION_REPOSITORY = ConfigurationRepository(
            DEFAULT_SMSC_PRIMARY,
            DEFAULT_SMSC_SECONDARY,
            LOGGER
        )
        private val ROUTING_SIGNAL_RESOLVER = RoutingSignalResolver(LOGGER)

        @Volatile
        private var runtimeConfig: SmscSelectionConfig = CONFIGURATION_REPOSITORY.buildDefaultConfig()
    }

    private val activeHookHandles = Collections.newSetFromMap(ConcurrentHashMap<XposedInterface.HookHandle, Boolean>())
    private var remotePrefsRef: SharedPreferences? = null
    private var prefsChangeListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    @Volatile
    private var processInitialized = false

    override fun onPackageReady(param: PackageReadyParam) {
        ensureProcessInitialized()

        if (!SmscRuntimeConfig.shouldHandlePackage(param.packageName, runtimeConfig.targetPackages)) {
            LOGGER.diagnostic("package_skipped", "scope=not_targeted")
            return
        }

        val scopeKey = "${param.packageName}|${System.identityHashCode(param.classLoader)}"
        if (HOOKED_SCOPES.contains(scopeKey)) {
            return
        }

        val smsManagerClass = runCatching {
            Class.forName("android.telephony.SmsManager", false, param.classLoader)
        }.getOrNull() ?: run {
            LOGGER.info("sms_manager_unavailable")
            return
        }

        val hookedCount = hookSupportedSendMethods(smsManagerClass)
        if (hookedCount > 0) {
            HOOKED_SCOPES.add(scopeKey)
        }
    }

    private fun ensureProcessInitialized() {
        if (processInitialized) return
        synchronized(this) {
            if (processInitialized) return

            val remotePrefs = runCatching { getRemotePreferences(PREFS_NAME) }.getOrNull()
            updateConfigFromPrefs(remotePrefs)

            if (remotePrefs != null) {
                val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
                    updateConfigFromPrefs(remotePrefs)
                }
                remotePrefsRef = remotePrefs
                prefsChangeListener = listener
                remotePrefs.registerOnSharedPreferenceChangeListener(listener)
                processInitialized = true
            }
        }
    }

    override fun onHotReloading(param: HotReloadingParam): Boolean {
        return true
    }

    override fun onHotReloaded(param: HotReloadedParam) {
        super.onHotReloaded(param)
        synchronized(this) {
            for (handle in activeHookHandles) {
                runCatching { handle.unhook() }
            }
            activeHookHandles.clear()
            val listener = prefsChangeListener
            if (listener != null) {
                runCatching { remotePrefsRef?.unregisterOnSharedPreferenceChangeListener(listener) }
            }
            prefsChangeListener = null
            remotePrefsRef = null
            processInitialized = false
            HOOKED_SCOPES.clear()
        }
    }

    private fun updateConfigFromPrefs(prefs: SharedPreferences?) {
        val snapshot = CONFIGURATION_REPOSITORY.load(prefs, false)
        runtimeConfig = snapshot.selectionConfig
        LOGGER.setDiagnosticsEnabled(snapshot.diagnosticsEnabled)
    }

    @android.annotation.SuppressLint("NewApi")
    private fun hookSupportedSendMethods(clazz: Class<*>): Int {
        var hookedCount = 0
        val seenSignatures = HashSet<String>()
        for (method in clazz.declaredMethods) {
            val signature = HookSignatureRegistry.match(method) ?: continue
            if (!seenSignatures.add(signature.diagnosticName())) continue

            try {
                val handle = hook(method).intercept { chain ->
                    if (chain.args.size <= signature.smscArgumentIndex) {
                        return@intercept chain.proceed()
                    }

                    val signals = ROUTING_SIGNAL_RESOLVER.resolve(chain.thisObject)
                    val selection = SmscSelector.selectSmscDetailed(
                        signals.slotIndex,
                        signals.mccMnc,
                        signals.carrierName,
                        runtimeConfig
                    )

                    if (!selection.replacementAuthorized || selection.smsc == null) {
                        LOGGER.throttledDiagnostic(
                            "replacement_preserved",
                            "reason=" + selection.reason,
                            PRESERVED_DECISION_LOG_THROTTLE_MS
                        )
                        return@intercept chain.proceed()
                    }

                    val original = chain.getArg(signature.smscArgumentIndex)
                    if (selection.smsc == original) {
                        return@intercept chain.proceed()
                    }

                    val newArgs = chain.args.toTypedArray()
                    newArgs[signature.smscArgumentIndex] = selection.smsc
                    LOGGER.diagnostic("smsc_replaced", "reason=" + selection.reason)
                    return@intercept chain.proceed(newArgs)
                }
                activeHookHandles.add(handle)
                hookedCount++
                LOGGER.diagnostic("hook_installed", "signature=" + signature.diagnosticName())
            } catch (error: Throwable) {
                LOGGER.info("hook_install_failed")
                LOGGER.throttledFailure("hook:" + signature.methodName, error, 120_000L)
            }
        }
        LOGGER.info("hook_summary count=$hookedCount")
        return hookedCount
    }
}
