package app.aurora.launcher.core.data.usecase

import android.graphics.Rect
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.data.repository.AppCatalogRepository
import app.aurora.launcher.core.data.repository.LauncherSettingsRepository
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppShortcutItem
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.platform.BiometricAuthGateway
import app.aurora.launcher.core.platform.LauncherAppsGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

sealed interface LaunchTarget {
    val packageName: String
    val sourceBounds: Rect?

    data class Component(
        val key: ComponentKey,
        override val sourceBounds: Rect? = null,
    ) : LaunchTarget {
        override val packageName: String get() = key.packageName
    }

    data class Pinned(
        val item: WorkspaceItem.PinnedShortcut,
        override val sourceBounds: Rect? = null,
    ) : LaunchTarget {
        override val packageName: String get() = item.packageName
    }

    data class Dynamic(
        val shortcut: AppShortcutItem,
        override val sourceBounds: Rect? = null,
    ) : LaunchTarget {
        override val packageName: String get() = shortcut.packageName
    }
}

sealed interface LaunchAppResult {
    data object Success : LaunchAppResult
    data class Suspended(val packageName: String) : LaunchAppResult
    data class QuietModeUnpausing(val packageName: String) : LaunchAppResult
    data class BiometricRequired(
        val target: LaunchTarget,
        val appLabel: String,
    ) : LaunchAppResult
    data class Failed(val message: String) : LaunchAppResult
}

@Singleton
open class LaunchAppUseCase(
    private val appCatalogRepository: AppCatalogRepository,
    private val settingsRepository: LauncherSettingsRepository,
    private val launcherAppsGateway: LauncherAppsGateway,
    private val dispatchers: AuroraDispatchers = AuroraDispatchers(),
    private val isBiometricAvailable: (() -> Boolean)? = null,
) {
    @Inject
    constructor(
        appCatalogRepository: AppCatalogRepository,
        settingsRepository: LauncherSettingsRepository,
        launcherAppsGateway: LauncherAppsGateway,
        dispatchers: AuroraDispatchers,
        biometricAuthGateway: BiometricAuthGateway,
    ) : this(
        appCatalogRepository = appCatalogRepository,
        settingsRepository = settingsRepository,
        launcherAppsGateway = launcherAppsGateway,
        dispatchers = dispatchers,
        isBiometricAvailable = { biometricAuthGateway.isAuthenticationAvailable() },
    )

    private val recordScope = CoroutineScope(SupervisorJob() + dispatchers.io)

    private suspend fun resolveAppEntry(target: LaunchTarget): AppEntry? {
        val allApps = appCatalogRepository.cachedAppsOrNull() ?: appCatalogRepository.allApps.first()
        val targetSerial = when (target) {
            is LaunchTarget.Component -> target.key.userSerial
            is LaunchTarget.Pinned -> target.item.userSerial
            is LaunchTarget.Dynamic -> target.shortcut.userSerial
        }
        return when (target) {
            is LaunchTarget.Component -> allApps.firstOrNull { it.key == target.key }
            is LaunchTarget.Pinned, is LaunchTarget.Dynamic -> {
                val sameUser = allApps.filter {
                    it.key.packageName == target.packageName && it.key.userSerial == targetSerial
                }
                val pool = sameUser.ifEmpty { allApps.filter { it.key.packageName == target.packageName } }
                pool.firstOrNull { it.isLocked || it.isSuspended } ?: pool.firstOrNull()
            }
        }
    }

    suspend fun prepareLaunch(
        target: LaunchTarget,
        bypassBiometric: Boolean = false,
        isBiometricAvailable: (() -> Boolean)? = null,
    ): LaunchAppResult {
        val settings = settingsRepository.currentSettingsOrNull() ?: settingsRepository.settings.first()
        val entry = resolveAppEntry(target)

        if (entry != null && entry.isSuspended) {
            return LaunchAppResult.Suspended(target.packageName)
        }

        if (!bypassBiometric && settings.biometricAppLockEnabled && entry?.isLocked == true) {
            val authAvailable = (isBiometricAvailable ?: this.isBiometricAvailable)?.invoke() ?: true
            if (authAvailable) {
                val label = entry.label.ifBlank { target.packageName }
                return LaunchAppResult.BiometricRequired(target, label)
            }
        }

        return executeLaunch(target, entry)
    }

    open suspend fun executeLaunch(
        target: LaunchTarget,
        cachedEntry: AppEntry? = null,
    ): LaunchAppResult {
        val resolvedEntry = cachedEntry ?: when (target) {
            is LaunchTarget.Component -> null
            is LaunchTarget.Pinned, is LaunchTarget.Dynamic -> resolveAppEntry(target)
        }
        val result = when (target) {
            is LaunchTarget.Component -> launcherAppsGateway.launchActivity(target.key, target.sourceBounds)
            is LaunchTarget.Pinned -> launcherAppsGateway.launchShortcut(
                packageName = target.item.packageName,
                shortcutId = target.item.shortcutId,
                userSerial = target.item.userSerial,
                sourceBounds = target.sourceBounds,
            )
            is LaunchTarget.Dynamic -> launcherAppsGateway.launchShortcut(
                packageName = target.shortcut.packageName,
                shortcutId = target.shortcut.id,
                userSerial = target.shortcut.userSerial,
                sourceBounds = target.sourceBounds,
            )
        }

        return when (result) {
            is SystemResult.Success -> {
                val compKey = when (target) {
                    is LaunchTarget.Component -> target.key
                    is LaunchTarget.Pinned -> resolvedEntry?.key
                    is LaunchTarget.Dynamic -> resolvedEntry?.key
                }
                if (compKey != null && compKey.activityClass.isNotBlank()) {
                    recordScope.launch {
                        runCatching { appCatalogRepository.recordAppLaunch(compKey) }
                    }
                }
                LaunchAppResult.Success
            }
            is SystemResult.Failure -> {
                if (result.reason == LauncherAppsGateway.QUIET_MODE_UNPAUSING_REASON) {
                    LaunchAppResult.QuietModeUnpausing(target.packageName)
                } else {
                    LaunchAppResult.Failed(result.reason)
                }
            }
        }
    }
}
