package app.aurora.launcher.core.platform

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.common.safeSystemCall
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

data class RawBadgeEntry(
    val packageName: String,
    val isOngoing: Boolean,
    val isGroupSummary: Boolean,
    val number: Int,
)

@Singleton
class NotificationBadgeStore @Inject constructor() {
    private val _countsByPackage = MutableStateFlow<Map<String, Int>>(emptyMap())
    val countsByPackage: StateFlow<Map<String, Int>> = _countsByPackage.asStateFlow()

    private val _listenerConnected = MutableStateFlow(false)
    val listenerConnected: StateFlow<Boolean> = _listenerConnected.asStateFlow()

    private val _listenerRevokedNoticePending = MutableStateFlow(false)
    val listenerRevokedNoticePending: StateFlow<Boolean> = _listenerRevokedNoticePending.asStateFlow()

    fun onConnected(entries: List<RawBadgeEntry>) {
        _listenerConnected.value = true
        _listenerRevokedNoticePending.value = false
        _countsByPackage.value = aggregateBadgeCounts(entries)
    }

    fun onNotificationsUpdated(entries: List<RawBadgeEntry>) {
        if (!_listenerConnected.value) _listenerConnected.value = true
        _countsByPackage.value = aggregateBadgeCounts(entries)
    }

    // Revoking NotificationListener access clears in-memory counts immediately and flags a one-time notice (E28, section 11.3).
    fun onDisconnected(permissionStillGranted: Boolean) {
        _listenerConnected.value = false
        _countsByPackage.value = emptyMap()
        if (!permissionStillGranted) {
            _listenerRevokedNoticePending.value = true
        }
    }

    fun clearAll() {
        _listenerConnected.value = false
        _countsByPackage.value = emptyMap()
        _listenerRevokedNoticePending.value = false
    }

    fun consumeRevokedNotice() {
        _listenerRevokedNoticePending.value = false
    }

    companion object {
        fun aggregateBadgeCounts(entries: List<RawBadgeEntry>): Map<String, Int> {
            val result = HashMap<String, Int>()
            for (entry in entries) {
                if (entry.isOngoing || entry.isGroupSummary) continue
                val increment = entry.number.coerceAtLeast(1)
                result[entry.packageName] = (result[entry.packageName] ?: 0) + increment
            }
            return result
        }
    }
}

enum class BadgeServiceCapability {
    UNSUPPORTED_IN_BUILD,
    PERMISSION_REQUIRED,
    GRANTED,
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface NotificationBadgeEntryPoint {
    fun badgeStore(): NotificationBadgeStore
    fun badgeGateway(): NotificationBadgeGateway
}

open class NotificationBadgeGateway(
    private val context: Context? = null,
) {
    // Query PackageManager by action intent rather than class literal so R8 strips the service in sideload builds.
    open fun readCapability(): BadgeServiceCapability {
        val ctx = context ?: return BadgeServiceCapability.UNSUPPORTED_IN_BUILD
        val declaredServices = safeSystemCall {
            val query = Intent("android.service.notification.NotificationListenerService")
                .setPackage(ctx.packageName)
            @Suppress("DEPRECATION")
            ctx.packageManager.queryIntentServices(query, 0)
                .mapNotNull { it.serviceInfo?.name }
        }.getOrNull().orEmpty()
        val enabled = safeSystemCall {
            Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")
        }.getOrNull().orEmpty()
        return resolveCapability(
            packageName = ctx.packageName,
            declaredServiceNames = declaredServices,
            enabledListenersColonSeparated = enabled,
        )
    }

    open fun isNotificationAccessGranted(): Boolean {
        return readCapability() == BadgeServiceCapability.GRANTED
    }

    open fun requestRebindService(): Boolean {
        val ctx = context ?: return false
        return safeSystemCall {
            val cn = ComponentName(ctx, "app.aurora.launcher.core.platform.AuroraNotificationListenerService")
            NotificationListenerService.requestRebind(cn)
            true
        }.getOrNull() ?: false
    }

    open fun openNotificationListenerSettings(): SystemResult<Unit> {
        val ctx = context ?: return SystemResult.Failure("No context")
        return safeSystemCall {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
        }
    }

    companion object {
        fun resolveCapability(
            packageName: String,
            declaredServiceNames: List<String>,
            enabledListenersColonSeparated: String,
        ): BadgeServiceCapability {
            if (declaredServiceNames.isEmpty()) return BadgeServiceCapability.UNSUPPORTED_IN_BUILD
            val enabledTokens = enabledListenersColonSeparated
                .split(':')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
            val isGranted = declaredServiceNames.any { serviceClassName ->
                val resolvedName = if (serviceClassName.startsWith(".")) {
                    "$packageName$serviceClassName"
                } else {
                    serviceClassName
                }
                val full = "$packageName/$resolvedName"
                val short = if (resolvedName.startsWith("$packageName.")) {
                    "$packageName/${resolvedName.removePrefix(packageName)}"
                } else {
                    full
                }
                full in enabledTokens || short in enabledTokens
            }
            return if (isGranted) BadgeServiceCapability.GRANTED else BadgeServiceCapability.PERMISSION_REQUIRED
        }
    }
}

internal class NotificationListenerLifecycleHelper(
    private val badgeStore: NotificationBadgeStore,
    private val isNotificationAccessGranted: () -> Boolean,
    private val badgeExecutor: ExecutorService,
    private val requestRebindAction: () -> Unit,
    private val isConnected: AtomicBoolean = AtomicBoolean(false),
    private val pendingRefresh: AtomicReference<ScheduledFuture<*>?> = AtomicReference(null),
) {
    fun onListenerDisconnected() {
        isConnected.set(false)
        pendingRefresh.getAndSet(null)?.cancel(false)
        // Update badgeStore synchronously so an immediate onDestroy() -> shutdownNow() never drops cleanup or revoked notice.
        val stillGranted = safeSystemCall { isNotificationAccessGranted() }.getOrNull() ?: false
        badgeStore.onDisconnected(permissionStillGranted = stillGranted)
        if (stillGranted) {
            val submitted = safeSystemCall {
                badgeExecutor.execute {
                    safeSystemCall { requestRebindAction() }
                }
                true
            }.getOrNull() ?: false
            if (!submitted) {
                safeSystemCall { requestRebindAction() }
            }
        }
    }

    fun onDestroy() {
        isConnected.set(false)
        pendingRefresh.getAndSet(null)?.cancel(false)
        safeSystemCall { badgeExecutor.shutdownNow() }
    }
}

class AuroraNotificationListenerService : NotificationListenerService() {

    companion object {
        private const val REFRESH_DEBOUNCE_MS = 120L
    }

    private val entryPoint: NotificationBadgeEntryPoint by lazy {
        EntryPointAccessors.fromApplication(
            applicationContext,
            NotificationBadgeEntryPoint::class.java,
        )
    }

    private val badgeExecutor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "aurora-badge-worker").apply {
            isDaemon = true
        }
    }
    private val pendingRefresh = AtomicReference<ScheduledFuture<*>?>(null)
    private val isConnected = AtomicBoolean(false)
    private val lifecycleHelper: NotificationListenerLifecycleHelper by lazy {
        NotificationListenerLifecycleHelper(
            badgeStore = entryPoint.badgeStore(),
            isNotificationAccessGranted = { entryPoint.badgeGateway().isNotificationAccessGranted() },
            badgeExecutor = badgeExecutor,
            requestRebindAction = {
                requestRebind(ComponentName(this, AuroraNotificationListenerService::class.java))
            },
            isConnected = isConnected,
            pendingRefresh = pendingRefresh,
        )
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected.set(true)
        pendingRefresh.getAndSet(null)?.cancel(false)
        safeSystemCall {
            badgeExecutor.execute {
                if (!isConnected.get()) return@execute
                entryPoint.badgeStore().onConnected(snapshotActiveEntries())
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        scheduleDebouncedRefresh()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        scheduleDebouncedRefresh()
    }

    override fun onListenerDisconnected() {
        lifecycleHelper.onListenerDisconnected()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        lifecycleHelper.onDestroy()
        super.onDestroy()
    }

    private fun scheduleDebouncedRefresh() {
        if (!isConnected.get()) return
        val nextFuture = safeSystemCall {
            badgeExecutor.schedule(
                Runnable {
                    if (!isConnected.get()) return@Runnable
                    entryPoint.badgeStore().onNotificationsUpdated(snapshotActiveEntries())
                },
                REFRESH_DEBOUNCE_MS,
                TimeUnit.MILLISECONDS,
            )
        }.getOrNull() ?: return
        pendingRefresh.getAndSet(nextFuture)?.cancel(false)
    }

    // Only package name, ongoing/group flags, and badge number are read; notification text/PII is never accessed (section 11.3).
    private fun snapshotActiveEntries(): List<RawBadgeEntry> {
        val active = safeSystemCall { activeNotifications?.toList().orEmpty() }.getOrNull().orEmpty()
        return active.mapNotNull { sbn ->
            val pkg = sbn.packageName ?: return@mapNotNull null
            if (pkg == packageName) return@mapNotNull null
            val flags = sbn.notification?.flags ?: 0
            val ongoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0
            val groupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0
            val number = sbn.notification?.number ?: 1
            RawBadgeEntry(
                packageName = pkg,
                isOngoing = ongoing,
                isGroupSummary = groupSummary,
                number = number,
            )
        }
    }
}
