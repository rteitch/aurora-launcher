package app.aurora.launcher.core.platform

import android.app.Activity
import android.app.ActivityOptions
import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.common.safeSystemCall
import app.aurora.launcher.core.model.AppClassificationHints
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppLibraryClassifier
import app.aurora.launcher.core.model.AppShortcutItem
import app.aurora.launcher.core.model.CatalogInvalidationEvent
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.LibraryGroup
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.RemovedPackage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class InstalledCatalogSnapshot(
    val apps: List<AppEntry>,
    val isPrivateSpaceLocked: Boolean,
    val uninstalledOrHiddenPackages: Set<String> = emptySet(),
    val hasWorkProfile: Boolean = false,
    val workProfileUserSerial: Long? = null,
    val isWorkProfilePaused: Boolean = false,
    val hasPrivateSpace: Boolean = false,
    val privateSpaceUserSerial: Long? = null,
)

open class LauncherAppsGateway(
    private val context: Context? = null,
    private val dispatchers: AuroraDispatchers? = null,
) {
    companion object {
        const val QUIET_MODE_UNPAUSING_REASON: String = "QUIET_MODE_UNPAUSING"
        private const val PLAY_STORE_DETAILS_PREFIX: String = "https://play.google.com/store/apps/details?id="
        private const val CATALOG_INVALIDATION_COALESCE_MS: Long = 400L
        private const val PROFILE_BADGE_SENTINEL: String = "Aurora"
        private val USER_HANDLE_ID_REGEX = Regex("""UserHandle\{(\d+)\}""")

        internal fun parseUserIdFromHandleString(handleText: String?): Int? {
            if (handleText.isNullOrBlank()) return null
            return USER_HANDLE_ID_REGEX.find(handleText)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }

        internal fun resolveSecondaryProfileBadgeLegacy(
            userId: Int?,
            badgedLabel: String?,
            sentinelLabel: String = PROFILE_BADGE_SENTINEL,
        ): ProfileBadge {
            // Known OEM dual/clone profile user IDs: Samsung Dual Messenger (95), Xiaomi/Oplus/Vivo/Transsion Clone (999).
            if (userId == 95 || userId == 999 || (userId != null && userId >= 900)) {
                return ProfileBadge.CLONE
            }
            val lower = badgedLabel?.lowercase(Locale.ROOT).orEmpty()
            if (lower.contains("private") || lower.contains("privat")) {
                return ProfileBadge.PRIVATE
            }
            if (
                lower.contains("clone") ||
                lower.contains("dual") ||
                lower.contains("twin") ||
                lower.contains("parallel") ||
                lower.contains("ganda")
            ) {
                return ProfileBadge.CLONE
            }
            // Managed work profiles receive a non-identity badged label on AOSP/OEM builds; high-ID unbadged users are clones.
            if (userId != null && userId >= 90 && (badgedLabel.isNullOrBlank() || badgedLabel == sentinelLabel)) {
                return ProfileBadge.CLONE
            }
            return ProfileBadge.WORK
        }

        internal fun buildShareAppText(
            packageName: String,
            label: String,
            formattedMessage: String? = null,
        ): String {
            val custom = formattedMessage?.trim()?.takeIf { it.isNotEmpty() }
            if (custom != null) return custom
            val displayLabel = label.trim().ifEmpty { packageName }
            return "$displayLabel: $PLAY_STORE_DETAILS_PREFIX$packageName"
        }

        internal fun selectShortcutQueryCandidates(
            apps: List<AppEntry>,
            maxApps: Int,
        ): List<AppEntry> {
            val cap = maxApps.coerceAtLeast(0)
            if (cap == 0 || apps.isEmpty()) return emptyList()
            val seenPackages = HashSet<Pair<String, Long>>()
            return apps
                .asSequence()
                .filter { !it.isHidden && !it.isSuspended && !it.isQuietModePaused }
                .sortedWith(
                    compareByDescending<AppEntry> { it.launchCount }
                        .thenByDescending { it.lastLaunchEpochMs ?: 0L }
                        .thenBy { it.sortKey },
                )
                .filter { seenPackages.add(it.key.packageName to it.key.userSerial) }
                .take(cap)
                .toList()
        }
    }
    private data class CachedPackageClassification(
        val sourceDir: String?,
        val hints: AppClassificationHints,
        val updateTimeEpochMs: Long,
    )

    private val launcherApps = context?.getSystemService(LauncherApps::class.java)
    private val userManager = context?.getSystemService(UserManager::class.java)
    private val packageClassificationCache = ConcurrentHashMap<String, CachedPackageClassification>()

    private var activeRootView: WeakReference<android.view.View>? = null
    private var currentActivityRef: WeakReference<Activity>? = null

    init {
        (context as? Application)?.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) {
                    currentActivityRef = WeakReference(activity)
                }

                override fun onActivityPaused(activity: Activity) {
                    if (currentActivityRef?.get() == activity) {
                        currentActivityRef = null
                    }
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
                override fun onActivityStarted(activity: Activity) {}
                override fun onActivityStopped(activity: Activity) {}
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
                override fun onActivityDestroyed(activity: Activity) {
                    if (currentActivityRef?.get() == activity) {
                        currentActivityRef = null
                    }
                }
            },
        )
    }

    open fun attachRootView(view: android.view.View) {
        activeRootView = WeakReference(view)
    }

    open fun detachRootView(view: android.view.View) {
        if (activeRootView?.get() == view) {
            activeRootView = null
        }
    }

    private fun buildTransitionOptions(sourceBounds: Rect?): Bundle? {
        if (sourceBounds == null || sourceBounds.width() <= 0 || sourceBounds.height() <= 0) {
            return null
        }
        val targetView = activeRootView?.get()
            ?: currentActivityRef?.get()?.window?.decorView
        if (targetView == null || !targetView.isAttachedToWindow) {
            return null
        }
        return runCatching {
            ActivityOptions.makeClipRevealAnimation(
                targetView,
                sourceBounds.left,
                sourceBounds.top,
                sourceBounds.width(),
                sourceBounds.height(),
            ).toBundle()
        }.getOrElse {
            runCatching {
                ActivityOptions.makeScaleUpAnimation(
                    targetView,
                    sourceBounds.left,
                    sourceBounds.top,
                    sourceBounds.width(),
                    sourceBounds.height(),
                ).toBundle()
            }.getOrNull()
        }
    }

    private fun resolveUserSerial(user: UserHandle?): Long {
        if (user == null) return 0L
        return safeSystemCall { userManager?.getSerialNumberForUser(user) ?: 0L }.getOrNull() ?: 0L
    }

    open val catalogInvalidationEvents: Flow<CatalogInvalidationEvent> =
        if (context == null) {
            kotlinx.coroutines.flow.emptyFlow()
        } else {
            callbackFlow {
                val mainHandler = Handler(Looper.getMainLooper())
                val pendingLock = Any()
                val pendingRemoved = LinkedHashSet<RemovedPackage>()
                val pendingChanged = LinkedHashSet<String>()
                var pendingFullInvalidation = false
                var flushJob: Job? = null

                fun scheduleInvalidation(
                    removed: Collection<RemovedPackage> = emptyList(),
                    changed: Collection<String> = emptyList(),
                    readded: Collection<RemovedPackage> = emptyList(),
                    fullInvalidation: Boolean = false,
                ) {
                    removed.forEach { packageClassificationCache.remove(it.packageName) }
                    changed.forEach { packageClassificationCache.remove(it) }
                    synchronized(pendingLock) {
                        if (readded.isNotEmpty()) {
                            pendingRemoved.removeAll(readded.toSet())
                        }
                        pendingRemoved.addAll(removed)
                        pendingChanged.addAll(changed)
                        if (fullInvalidation) {
                            pendingFullInvalidation = true
                        }
                        flushJob?.cancel()
                        flushJob = launch {
                            delay(CATALOG_INVALIDATION_COALESCE_MS)
                            val event = synchronized(pendingLock) {
                                val outRemoved = if (pendingRemoved.isEmpty()) {
                                    emptySet()
                                } else {
                                    LinkedHashSet(pendingRemoved).also { pendingRemoved.clear() }
                                }
                                val outChanged = if (pendingChanged.isEmpty()) {
                                    emptySet()
                                } else {
                                    LinkedHashSet(pendingChanged).also { pendingChanged.clear() }
                                }
                                val outFull = pendingFullInvalidation
                                pendingFullInvalidation = false
                                CatalogInvalidationEvent(
                                    removed = outRemoved,
                                    changedPackages = outChanged,
                                    fullInvalidation = outFull,
                                )
                            }
                            trySend(event)
                        }
                    }
                }

                val callback = object : LauncherApps.Callback() {
                    override fun onPackageRemoved(packageName: String?, user: UserHandle?) {
                        val pkg = packageName?.takeIf { it.isNotBlank() }
                        val serial = resolveUserSerial(user)
                        scheduleInvalidation(
                            removed = if (pkg != null) listOf(RemovedPackage(pkg, serial)) else emptyList(),
                        )
                    }

                    override fun onPackageAdded(packageName: String?, user: UserHandle?) {
                        val pkg = packageName?.takeIf { it.isNotBlank() }
                        val serial = resolveUserSerial(user)
                        scheduleInvalidation(
                            changed = if (pkg != null) listOf(pkg) else emptyList(),
                            readded = if (pkg != null) listOf(RemovedPackage(pkg, serial)) else emptyList(),
                        )
                    }

                    override fun onPackageChanged(packageName: String?, user: UserHandle?) {
                        val pkg = packageName?.takeIf { it.isNotBlank() }
                        scheduleInvalidation(
                            changed = if (pkg != null) listOf(pkg) else emptyList(),
                        )
                    }

                    override fun onPackagesAvailable(
                        packageNames: Array<out String>?,
                        user: UserHandle?,
                        replacing: Boolean,
                    ) {
                        val pkgs = packageNames?.filter { it.isNotBlank() }.orEmpty()
                        val serial = resolveUserSerial(user)
                        scheduleInvalidation(
                            changed = pkgs,
                            readded = pkgs.map { RemovedPackage(it, serial) },
                        )
                    }

                    override fun onPackagesUnavailable(
                        packageNames: Array<out String>?,
                        user: UserHandle?,
                        replacing: Boolean,
                    ) {
                        val pkgs = packageNames?.filter { it.isNotBlank() }.orEmpty()
                        if (replacing) {
                            scheduleInvalidation(changed = pkgs)
                        } else {
                            val serial = resolveUserSerial(user)
                            scheduleInvalidation(
                                removed = pkgs.map { RemovedPackage(it, serial) },
                            )
                        }
                    }

                    override fun onPackagesSuspended(packageNames: Array<out String>?, user: UserHandle?) {
                        val pkgs = packageNames?.filter { it.isNotBlank() }.orEmpty()
                        scheduleInvalidation(changed = pkgs)
                    }

                    override fun onPackagesUnsuspended(packageNames: Array<out String>?, user: UserHandle?) {
                        val pkgs = packageNames?.filter { it.isNotBlank() }.orEmpty()
                        scheduleInvalidation(changed = pkgs)
                    }
                }

                safeSystemCall {
                    launcherApps?.registerCallback(callback, mainHandler)
                }

                val profileFilter = IntentFilter().apply {
                    addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
                    addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
                    addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
                    addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
                    addAction(Intent.ACTION_LOCALE_CHANGED)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                        addAction(Intent.ACTION_PROFILE_ACCESSIBLE)
                        addAction(Intent.ACTION_PROFILE_INACCESSIBLE)
                    }
                }
                val profileReceiver = object : BroadcastReceiver() {
                    override fun onReceive(ctx: Context?, intent: Intent?) {
                        scheduleInvalidation(fullInvalidation = true)
                    }
                }
                ContextCompat.registerReceiver(
                    context,
                    profileReceiver,
                    profileFilter,
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )

                awaitClose {
                    synchronized(pendingLock) {
                        flushJob?.cancel()
                        flushJob = null
                        pendingRemoved.clear()
                        pendingChanged.clear()
                        pendingFullInvalidation = false
                    }
                    safeSystemCall { launcherApps?.unregisterCallback(callback) }
                    safeSystemCall { context.unregisterReceiver(profileReceiver) }
                }
            }
        }

    open val catalogInvalidations: Flow<Set<String>> = catalogInvalidationEvents.map { event ->
        if (event.removed.isEmpty()) {
            emptySet()
        } else {
            event.removed.mapTo(LinkedHashSet()) { it.packageName }
        }
    }

    open suspend fun queryInstalledCatalog(): InstalledCatalogSnapshot = withContext(dispatchers?.io ?: kotlinx.coroutines.Dispatchers.IO) {
        val profiles = safeSystemCall { userManager?.userProfiles.orEmpty() }
            .getOrNull()
            .orEmpty()
            .ifEmpty { safeSystemCall { listOf(Process.myUserHandle()) }.getOrNull().orEmpty() }

        val entries = ArrayList<AppEntry>()
        var privateSpaceLocked = false
        var hasWorkProfile = false
        var workProfileUserSerial: Long? = null
        var isWorkProfilePaused = false
        var hasPrivateSpace = false
        var privateSpaceUserSerial: Long? = null

        for (profile in profiles) {
            val serial = safeSystemCall { userManager?.getSerialNumberForUser(profile) ?: 0L }.getOrNull() ?: 0L
            val badge = resolveProfileBadge(profile, serial)
            val quietMode = safeSystemCall { userManager?.isQuietModeEnabled(profile) == true }.getOrNull() ?: false

            if (badge == ProfileBadge.WORK) {
                hasWorkProfile = true
                workProfileUserSerial = serial
                isWorkProfilePaused = quietMode
            } else if (badge == ProfileBadge.PRIVATE) {
                hasPrivateSpace = true
                privateSpaceUserSerial = serial
            }

            // Private Space apps must not be indexed or displayed while the profile is locked (E10).
            if (badge == ProfileBadge.PRIVATE && quietMode) {
                privateSpaceLocked = true
                continue
            }

            val activityList = safeSystemCall {
                launcherApps?.getActivityList(null, profile).orEmpty()
            }.getOrNull().orEmpty()

            for (info in activityList) {
                val pkg = info.componentName.packageName
                if (pkg == context?.packageName) continue
                entries += mapActivityToAppEntry(
                    info = info,
                    userSerial = serial,
                    profileBadge = badge,
                    isQuietModePaused = quietMode && badge == ProfileBadge.WORK,
                )
            }
        }

        InstalledCatalogSnapshot(
            apps = entries.sortedWith(
                compareBy<AppEntry> { it.sortKey }
                    .thenBy { it.profileBadge.ordinal }
                    .thenBy { it.key.packageName }
                    .thenBy { it.key.activityClass },
            ),
            isPrivateSpaceLocked = privateSpaceLocked,
            hasWorkProfile = hasWorkProfile,
            workProfileUserSerial = workProfileUserSerial,
            isWorkProfilePaused = isWorkProfilePaused,
            hasPrivateSpace = hasPrivateSpace,
            privateSpaceUserSerial = privateSpaceUserSerial,
        )
    }

    open fun launchActivity(key: ComponentKey, sourceBounds: Rect? = null): SystemResult<Unit> {
        val service = launcherApps ?: return SystemResult.Failure("LauncherApps service unavailable")
        val handle = safeSystemCall { resolveUserHandle(key.userSerial) }.getOrNull()
            ?: return SystemResult.Failure("User profile unavailable")
        val quietMode = safeSystemCall { userManager?.isQuietModeEnabled(handle) == true }.getOrNull() ?: false
        if (quietMode) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val requested = safeSystemCall {
                    userManager?.requestQuietModeEnabled(false, handle) == true
                }.getOrNull() ?: false
                if (requested) {
                    val stillPaused = safeSystemCall {
                        userManager?.isQuietModeEnabled(handle) == true
                    }.getOrNull() ?: true
                    if (stillPaused) {
                        return SystemResult.Failure(QUIET_MODE_UNPAUSING_REASON)
                    }
                    return safeSystemCall {
                        val component = ComponentName(key.packageName, key.activityClass)
                        val options = buildTransitionOptions(sourceBounds)
                        service.startMainActivity(component, handle, sourceBounds, options)
                    }
                }
            }
            return SystemResult.Failure("Profile is paused in quiet mode")
        }
        return safeSystemCall {
            val component = ComponentName(key.packageName, key.activityClass)
            val options = buildTransitionOptions(sourceBounds)
            service.startMainActivity(component, handle, sourceBounds, options)
        }
    }

    private fun mapShortcutInfo(
        info: android.content.pm.ShortcutInfo,
        userSerial: Long,
    ): AppShortcutItem {
        val shortText = info.shortLabel?.toString()?.takeIf { it.isNotBlank() }
            ?: info.longLabel?.toString().orEmpty()
        val longText = info.longLabel?.toString()?.takeIf { it.isNotBlank() } ?: shortText
        return AppShortcutItem(
            id = info.id,
            packageName = info.`package`,
            userSerial = userSerial,
            shortLabel = shortText,
            longLabel = longText,
            isDynamic = info.isDynamic,
        )
    }

    private fun queryAppShortcutsForHandle(
        key: ComponentKey,
        handle: UserHandle,
    ): List<AppShortcutItem> = safeSystemCall {
        val query = LauncherApps.ShortcutQuery().apply {
            setPackage(key.packageName)
            setActivity(ComponentName(key.packageName, key.activityClass))
            setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
            )
        }
        launcherApps?.getShortcuts(query, handle)
            .orEmpty()
            .filter { it.isEnabled }
            .sortedBy { it.rank }
            .take(4)
            .map { info -> mapShortcutInfo(info, key.userSerial) }
    }.getOrNull().orEmpty()

    open suspend fun queryAppShortcuts(key: ComponentKey): List<AppShortcutItem> =
        withContext(dispatchers?.io ?: kotlinx.coroutines.Dispatchers.IO) {
            val hasPerm = safeSystemCall { launcherApps?.hasShortcutHostPermission() == true }.getOrNull() ?: false
            if (!hasPerm) return@withContext emptyList()
            val handle = safeSystemCall { resolveUserHandle(key.userSerial) }.getOrNull()
                ?: return@withContext emptyList()
            queryAppShortcutsForHandle(key, handle)
        }

    open suspend fun queryAllAppShortcuts(
        apps: List<AppEntry>,
        maxApps: Int = 24,
    ): List<AppShortcutItem> = withContext(dispatchers?.io ?: kotlinx.coroutines.Dispatchers.IO) {
        if (maxApps <= 0 || apps.isEmpty()) return@withContext emptyList()
        val hasPerm = safeSystemCall { launcherApps?.hasShortcutHostPermission() == true }.getOrNull() ?: false
        if (!hasPerm) return@withContext emptyList()

        val candidates = selectShortcutQueryCandidates(apps, maxApps)
        if (candidates.isEmpty()) return@withContext emptyList()

        val byProfile = LinkedHashMap<Long, MutableList<AppEntry>>()
        for (app in candidates) {
            byProfile.getOrPut(app.key.userSerial) { ArrayList() }.add(app)
        }

        val shortcutsByApp = HashMap<Pair<String, Long>, List<AppShortcutItem>>(candidates.size)
        for ((userSerial, profileApps) in byProfile) {
            val handle = safeSystemCall { resolveUserHandle(userSerial) }.getOrNull() ?: continue
            val batchResult = safeSystemCall {
                val batchQuery = LauncherApps.ShortcutQuery().apply {
                    setQueryFlags(
                        LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                            LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                            LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
                    )
                }
                launcherApps?.getShortcuts(batchQuery, handle)
            }
            if (batchResult is SystemResult.Success && batchResult.data != null) {
                val allowedPackages = profileApps.mapTo(HashSet(profileApps.size)) { it.key.packageName }
                val groupedByPkg = HashMap<String, MutableList<android.content.pm.ShortcutInfo>>()
                for (info in batchResult.data) {
                    if (!info.isEnabled) continue
                    val pkg = info.`package`
                    if (pkg in allowedPackages) {
                        groupedByPkg.getOrPut(pkg) { ArrayList() }.add(info)
                    }
                }
                for (app in profileApps) {
                    val items = groupedByPkg[app.key.packageName]
                        .orEmpty()
                        .sortedBy { it.rank }
                        .take(4)
                        .map { info -> mapShortcutInfo(info, userSerial) }
                    shortcutsByApp[app.key.packageName to userSerial] = items
                }
            } else {
                // Fallback for OEMs rejecting package-less ShortcutQuery; permission & UserHandle already resolved once.
                for (app in profileApps) {
                    shortcutsByApp[app.key.packageName to userSerial] =
                        queryAppShortcutsForHandle(app.key, handle)
                }
            }
        }

        val collected = ArrayList<AppShortcutItem>()
        val seen = HashSet<String>()
        for (app in candidates) {
            val shortcuts = shortcutsByApp[app.key.packageName to app.key.userSerial].orEmpty()
            for (shortcut in shortcuts) {
                val dedupeKey = "${shortcut.packageName}|${shortcut.userSerial}|${shortcut.id}"
                if (seen.add(dedupeKey)) {
                    collected.add(shortcut)
                }
            }
        }
        collected
    }

    open fun shareApp(
        key: ComponentKey,
        label: String,
        formattedMessage: String? = null,
    ): Boolean {
        val ctx = context ?: return false
        if (key.packageName.isBlank()) return false
        return safeSystemCall {
            val shareText = buildShareAppText(
                packageName = key.packageName,
                label = label,
                formattedMessage = formattedMessage,
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, label.trim().ifEmpty { key.packageName })
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            val chooserTitle = label.trim().ifEmpty { key.packageName }
            val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(chooser)
            true
        }.getOrNull() ?: false
    }

    open fun launchShortcut(
        packageName: String,
        shortcutId: String,
        userSerial: Long,
        sourceBounds: Rect? = null,
    ): SystemResult<Unit> {
        val service = launcherApps ?: return SystemResult.Failure("LauncherApps service unavailable")
        val handle = safeSystemCall { resolveUserHandle(userSerial) }.getOrNull()
            ?: return SystemResult.Failure("User profile unavailable")
        val quietMode = safeSystemCall { userManager?.isQuietModeEnabled(handle) == true }.getOrNull() ?: false
        if (quietMode) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val requested = safeSystemCall {
                    userManager?.requestQuietModeEnabled(false, handle) == true
                }.getOrNull() ?: false
                if (requested) {
                    val stillPaused = safeSystemCall {
                        userManager?.isQuietModeEnabled(handle) == true
                    }.getOrNull() ?: true
                    if (stillPaused) {
                        return SystemResult.Failure(QUIET_MODE_UNPAUSING_REASON)
                    }
                    return safeSystemCall {
                        val options = buildTransitionOptions(sourceBounds)
                        service.startShortcut(packageName, shortcutId, sourceBounds, options, handle)
                    }
                }
            }
            return SystemResult.Failure("Profile is paused in quiet mode")
        }
        return safeSystemCall {
            val options = buildTransitionOptions(sourceBounds)
            service.startShortcut(packageName, shortcutId, sourceBounds, options, handle)
        }
    }

    open fun openAppInfo(key: ComponentKey, sourceBounds: Rect? = null): SystemResult<Unit> {
        return safeSystemCall {
            val handle = resolveUserHandle(key.userSerial)
            val component = ComponentName(key.packageName, key.activityClass)
            if (launcherApps != null) {
                launcherApps.startAppDetailsActivity(component, handle, sourceBounds, null)
            } else {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", key.packageName, null),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context?.startActivity(intent)
            }
        }
    }

    open fun requestUninstall(key: ComponentKey): SystemResult<Unit> {
        return safeSystemCall {
            val intent = Intent(
                Intent.ACTION_DELETE,
                Uri.fromParts("package", key.packageName, null),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(Intent.EXTRA_USER, resolveUserHandle(key.userSerial))
            }
            context?.startActivity(intent)
        }
    }

    open fun requestUnlockPrivateSpace(): Boolean {
        return safeSystemCall {
            val profiles = userManager?.userProfiles.orEmpty()
            for (profile in profiles) {
                val serial = userManager?.getSerialNumberForUser(profile) ?: 0L
                val badge = resolveProfileBadge(profile, serial)
                if (badge == ProfileBadge.PRIVATE && userManager?.isQuietModeEnabled(profile) == true) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        return@safeSystemCall userManager?.requestQuietModeEnabled(false, profile) == true
                    }
                }
            }
            false
        }.getOrNull() ?: false
    }

    open fun lockPrivateSpace(): Boolean {
        return safeSystemCall {
            val profiles = userManager?.userProfiles.orEmpty()
            for (profile in profiles) {
                val serial = userManager?.getSerialNumberForUser(profile) ?: 0L
                val badge = resolveProfileBadge(profile, serial)
                if (badge == ProfileBadge.PRIVATE && userManager?.isQuietModeEnabled(profile) == false) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        return@safeSystemCall userManager?.requestQuietModeEnabled(true, profile) == true
                    }
                }
            }
            false
        }.getOrNull() ?: false
    }

    open fun setQuietModeEnabled(userSerial: Long, enabled: Boolean): Boolean {
        return try {
            val handle = resolveUserHandle(userSerial)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                userManager?.requestQuietModeEnabled(enabled, handle) == true
            } else {
                false
            }
        } catch (e: SecurityException) {
            // Thrown if launcher is not the default home app or lacks permission
            false
        } catch (_: Exception) {
            false
        }
    }

    open fun requestUnpauseQuietMode(userSerial: Long): Boolean {
        return setQuietModeEnabled(userSerial, false)
    }

    private fun mapActivityToAppEntry(
        info: LauncherActivityInfo,
        userSerial: Long,
        profileBadge: ProfileBadge,
        isQuietModePaused: Boolean,
    ): AppEntry {
        val appInfo = info.applicationInfo
        val pkg = info.componentName.packageName
        val cls = info.componentName.className
        val label = info.label?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
        val sortKey = AppLibraryClassifier.buildSortKey(label)
        val isSystem = (appInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
        val isSuspended = (appInfo.flags and ApplicationInfo.FLAG_SUSPENDED) != 0 || !appInfo.enabled
        val category = appInfo.category.takeIf { it != ApplicationInfo.CATEGORY_UNDEFINED }
        var installTime = info.firstInstallTime.takeIf { it > 0L } ?: 0L
        var updateTime = installTime

        // Skip expensive getPackageInfo(GET_PERMISSIONS) IPC whenever Android system category or package rules already classify the app.
        val fastGroup = AppLibraryClassifier.classify(
            packageName = pkg,
            userOverride = null,
            systemCategory = category,
        )
        val classifiedGroup = if (category == null && fastGroup == LibraryGroup.OTHER) {
            val sourceDir = appInfo.sourceDir
            val cached = packageClassificationCache[pkg]?.takeIf { it.sourceDir == sourceDir }
            val hints = if (cached != null) {
                updateTime = cached.updateTimeEpochMs
                cached.hints
            } else {
                val pkgInfo = safeSystemCall {
                    context?.packageManager?.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
                }.getOrNull()
                if (installTime <= 0L) {
                    installTime = pkgInfo?.firstInstallTime ?: 0L
                }
                updateTime = pkgInfo?.lastUpdateTime ?: installTime
                val permissions = pkgInfo?.requestedPermissions?.toSet().orEmpty()
                AppClassificationHints(
                    handlesCameraIntent = permissions.contains(android.Manifest.permission.CAMERA),
                    handlesMapsIntent = permissions.contains(android.Manifest.permission.ACCESS_FINE_LOCATION),
                    handlesAudioVideoIntent = permissions.contains(android.Manifest.permission.RECORD_AUDIO),
                ).also { resolvedHints ->
                    packageClassificationCache[pkg] = CachedPackageClassification(
                        sourceDir = sourceDir,
                        hints = resolvedHints,
                        updateTimeEpochMs = updateTime,
                    )
                }
            }
            AppLibraryClassifier.classify(
                packageName = pkg,
                userOverride = null,
                systemCategory = null,
                hints = hints,
            )
        } else {
            fastGroup
        }

        return AppEntry(
            key = ComponentKey(
                packageName = pkg,
                activityClass = cls,
                userSerial = userSerial,
            ),
            label = label,
            sortKey = sortKey,
            systemCategory = category,
            libraryGroup = classifiedGroup,
            isSystemApp = isSystem,
            isSuspended = isSuspended,
            isQuietModePaused = isQuietModePaused,
            profileBadge = profileBadge,
            installTimeEpochMs = installTime,
            updateTimeEpochMs = updateTime,
        )
    }

    private fun resolveProfileBadge(profile: UserHandle, serial: Long): ProfileBadge {
        val myHandle = safeSystemCall { Process.myUserHandle() }.getOrNull()
        if (profile == myHandle || serial == 0L) {
            return ProfileBadge.PERSONAL
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val userInfo = safeSystemCall { launcherApps?.getLauncherUserInfo(profile) }.getOrNull()
            when (userInfo?.userType) {
                UserManager.USER_TYPE_PROFILE_PRIVATE -> return ProfileBadge.PRIVATE
                UserManager.USER_TYPE_PROFILE_CLONE -> return ProfileBadge.CLONE
                UserManager.USER_TYPE_PROFILE_MANAGED -> return ProfileBadge.WORK
            }
        }
        val userId = parseUserIdFromHandleString(safeSystemCall { profile.toString() }.getOrNull())
        val badgedLabel = safeSystemCall {
            context?.packageManager?.getUserBadgedLabel(PROFILE_BADGE_SENTINEL, profile)?.toString()
        }.getOrNull()
        return resolveSecondaryProfileBadgeLegacy(
            userId = userId,
            badgedLabel = badgedLabel,
            sentinelLabel = PROFILE_BADGE_SENTINEL,
        )
    }

    open fun resolveUserHandle(userSerial: Long): UserHandle {
        return safeSystemCall { userManager?.getUserForSerialNumber(userSerial) }.getOrNull()
            ?: Process.myUserHandle()
    }
}
