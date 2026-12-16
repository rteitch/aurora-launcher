package app.aurora.launcher.core.platform

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Telephony
import android.telecom.TelecomManager
import app.aurora.launcher.core.common.safeSystemCall
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ProfileBadge
import java.util.Locale

enum class DefaultAppRole {
    DIALER, SMS, BROWSER, CAMERA, CLOCK, CALENDAR, GALLERY, CONTACTS, EMAIL, CALCULATOR
}

open class DefaultAppResolver(
    private val context: Context? = null,
) {
    private data class TimedRolePackageCache(
        val packageName: String?,
        val fetchedAtMs: Long,
    )

    @Volatile
    private var cachedDefaultDialer: TimedRolePackageCache? = null

    @Volatile
    private var cachedDefaultSms: TimedRolePackageCache? = null

    internal var clockMsProvider: () -> Long = {
        safeSystemCall { SystemClock.elapsedRealtime() }.getOrNull() ?: System.currentTimeMillis()
    }

    private fun readDefaultDialerPackageCached(ctx: Context): String? {
        val now = clockMsProvider()
        val cached = cachedDefaultDialer
        if (cached != null && (now - cached.fetchedAtMs) in 0L..DEFAULT_ROLE_CACHE_TTL_MS) {
            return cached.packageName
        }
        val fresh = safeSystemCall {
            ctx.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        }.getOrNull()
        cachedDefaultDialer = TimedRolePackageCache(packageName = fresh, fetchedAtMs = now)
        return fresh
    }

    private fun readDefaultSmsPackageCached(ctx: Context): String? {
        val now = clockMsProvider()
        val cached = cachedDefaultSms
        if (cached != null && (now - cached.fetchedAtMs) in 0L..DEFAULT_ROLE_CACHE_TTL_MS) {
            return cached.packageName
        }
        val fresh = safeSystemCall {
            Telephony.Sms.getDefaultSmsPackage(ctx)
        }.getOrNull()
        cachedDefaultSms = TimedRolePackageCache(packageName = fresh, fetchedAtMs = now)
        return fresh
    }

    internal fun clearRolePackageCache() {
        cachedDefaultDialer = null
        cachedDefaultSms = null
    }
    open fun resolvePreferredDockKeys(
        installedApps: List<AppEntry>,
        maxSlots: Int = 6,
    ): List<ComponentKey> {
        if (maxSlots <= 0 || installedApps.isEmpty()) return emptyList()
        val visible = installedApps.filter { !it.isHidden && it.profileBadge != ProfileBadge.PRIVATE }
        if (visible.isEmpty()) return emptyList()

        val result = ArrayList<ComponentKey>(minOf(maxSlots, DOCK_PRIORITY_ROLES.size))
        val usedPackages = HashSet<String>()
        for (role in DOCK_PRIORITY_ROLES) {
            if (result.size >= maxSlots) break
            val resolved = resolveDefaultAppForRole(role, visible) ?: continue
            val pkgLower = resolved.packageName.lowercase(Locale.ROOT)
            if (resolved !in result && usedPackages.add(pkgLower)) {
                result.add(resolved)
            }
        }
        return result
    }

    open fun resolveDefaultAppForRole(
        role: DefaultAppRole,
        installedApps: List<AppEntry>,
    ): ComponentKey? {
        val visible = installedApps.filter { !it.isHidden && it.profileBadge != ProfileBadge.PRIVATE }
        if (visible.isEmpty()) return null

        val ctx = context
        if (ctx != null) {
            resolveSystemDefaultForRole(ctx, role, visible)?.let { return it }
        }
        return resolveFallbackForRole(role, visible)
    }

    open fun resolveCanonicalIconPackAliases(key: ComponentKey): List<String> {
        val staticAliases = canonicalIconPackAliasesFor(key.packageName)
        if (staticAliases.isNotEmpty()) return staticAliases

        val ctx = context ?: return emptyList()
        val pkgLower = key.packageName.lowercase(Locale.ROOT)

        val defaultDialer = readDefaultDialerPackageCached(ctx)
        if (!defaultDialer.isNullOrBlank() && defaultDialer.equals(key.packageName, ignoreCase = true)) {
            return canonicalAliasesForRole(DefaultAppRole.DIALER, pkgLower)
        }

        val defaultSms = readDefaultSmsPackageCached(ctx)
        if (!defaultSms.isNullOrBlank() && defaultSms.equals(key.packageName, ignoreCase = true)) {
            return canonicalAliasesForRole(DefaultAppRole.SMS, pkgLower)
        }

        return emptyList()
    }

    open fun createClockLaunchIntent(): Intent {
        val fallback = Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val ctx = context ?: return fallback
        val pm = safeSystemCall { ctx.packageManager }.getOrNull() ?: return fallback

        // Prefer launching the resolved Clock app's main launcher activity (avoids OEM SET_ALARM permission denials).
        val probeIntents = listOf(
            Intent(AlarmClock.ACTION_SHOW_ALARMS),
            Intent(AlarmClock.ACTION_SET_ALARM),
        )
        for (probe in probeIntents) {
            val resolvedPkg = resolveActivityInfo(pm, probe)?.activityInfo?.packageName
            if (!isSystemResolverPackage(resolvedPkg)) {
                launchIntentForPackage(pm, resolvedPkg!!)?.let { return it }
            }
        }

        for (pkg in KNOWN_OEM_PACKAGES[DefaultAppRole.CLOCK].orEmpty()) {
            launchIntentForPackage(pm, pkg)?.let { return it }
        }

        findLauncherPackageByKeywords(pm, ROLE_KEYWORDS[DefaultAppRole.CLOCK].orEmpty())?.let { pkg ->
            launchIntentForPackage(pm, pkg)?.let { return it }
        }

        return fallback
    }

    open fun createCalendarLaunchIntent(): Intent {
        val categoryCalendar = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_APP_CALENDAR)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val ctx = context ?: return categoryCalendar
        val pm = safeSystemCall { ctx.packageManager }.getOrNull() ?: return categoryCalendar

        val resolvedCategoryPkg = resolveActivityInfo(pm, categoryCalendar)?.activityInfo?.packageName
        if (!isSystemResolverPackage(resolvedCategoryPkg)) {
            launchIntentForPackage(pm, resolvedCategoryPkg!!)?.let { return it }
            return categoryCalendar
        }

        val calendarUriIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse(buildCalendarTimeUriString(System.currentTimeMillis())),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val resolvedUriPkg = resolveActivityInfo(pm, calendarUriIntent)?.activityInfo?.packageName
        if (!isSystemResolverPackage(resolvedUriPkg)) {
            return calendarUriIntent
        }

        for (pkg in KNOWN_OEM_PACKAGES[DefaultAppRole.CALENDAR].orEmpty()) {
            launchIntentForPackage(pm, pkg)?.let { return it }
        }

        findLauncherPackageByKeywords(pm, ROLE_KEYWORDS[DefaultAppRole.CALENDAR].orEmpty())?.let { pkg ->
            launchIntentForPackage(pm, pkg)?.let { return it }
        }

        return calendarUriIntent
    }

    private fun resolveSystemDefaultForRole(
        ctx: Context,
        role: DefaultAppRole,
        visible: List<AppEntry>,
    ): ComponentKey? {
        val pm = safeSystemCall { ctx.packageManager }.getOrNull() ?: return null

        when (role) {
            DefaultAppRole.DIALER -> {
                val dialerPkg = readDefaultDialerPackageCached(ctx)
                matchInstalledPackage(dialerPkg, visible)?.let { return it }
            }
            DefaultAppRole.SMS -> {
                val smsPkg = readDefaultSmsPackageCached(ctx)
                matchInstalledPackage(smsPkg, visible)?.let { return it }
            }
            else -> Unit
        }

        for (intent in probeIntentsForRole(role)) {
            val resolved = resolveActivityInfo(pm, intent)
            val actInfo = resolved?.activityInfo
            if (actInfo != null && !isSystemResolverPackage(actInfo.packageName)) {
                matchInstalledComponent(actInfo.packageName, actInfo.name, visible)?.let { return it }
            }
            // If Android returned the ResolverActivity chooser (no default picked yet), inspect candidate handlers.
            val handlers = queryIntentActivities(pm, intent)
            val matchedEntries = handlers.mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (isSystemResolverPackage(pkg)) return@mapNotNull null
                findBestInstalledEntryForPackage(pkg, visible)
            }
            if (matchedEntries.isNotEmpty()) {
                val preferred = matchedEntries.firstOrNull { it.isSystemApp } ?: matchedEntries.first()
                return preferred.key
            }
        }
        return null
    }

    private fun probeIntentsForRole(role: DefaultAppRole): List<Intent> = when (role) {
        DefaultAppRole.DIALER -> listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:")),
        )
        DefaultAppRole.SMS -> listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
        )
        DefaultAppRole.BROWSER -> listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER),
        )
        DefaultAppRole.CAMERA -> listOf(
            Intent(MediaStore.ACTION_IMAGE_CAPTURE),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
        DefaultAppRole.CLOCK -> listOf(
            Intent(AlarmClock.ACTION_SHOW_ALARMS),
            Intent(AlarmClock.ACTION_SET_ALARM),
        )
        DefaultAppRole.CALENDAR -> listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR),
            Intent(Intent.ACTION_VIEW, Uri.parse(buildCalendarTimeUriString(System.currentTimeMillis()))),
        )
        DefaultAppRole.GALLERY -> listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY),
            Intent(Intent.ACTION_VIEW).setType("image/*"),
        )
        DefaultAppRole.CONTACTS -> listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS),
            Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI),
        )
        DefaultAppRole.EMAIL -> listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_EMAIL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")),
        )
        DefaultAppRole.CALCULATOR -> listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR),
        )
    }

    private fun resolveActivityInfo(pm: PackageManager, intent: Intent): ResolveInfo? {
        return safeSystemCall {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrNull()
    }

    private fun queryIntentActivities(pm: PackageManager, intent: Intent): List<ResolveInfo> {
        return safeSystemCall {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrNull().orEmpty()
    }

    private fun launchIntentForPackage(pm: PackageManager, packageName: String): Intent? {
        return safeSystemCall {
            pm.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }.getOrNull()
    }

    private fun findLauncherPackageByKeywords(pm: PackageManager, keywords: List<String>): String? {
        if (keywords.isEmpty()) return null
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = queryIntentActivities(pm, launcherIntent)
        for (keyword in keywords) {
            val hit = activities.firstOrNull { info ->
                val pkg = info.activityInfo?.packageName?.lowercase(Locale.ROOT) ?: return@firstOrNull false
                !isSystemResolverPackage(pkg) && pkg.contains(keyword)
            }
            if (hit != null) return hit.activityInfo.packageName
        }
        return null
    }

    companion object {
        internal const val DEFAULT_ROLE_CACHE_TTL_MS: Long = 30_000L

        internal fun buildCalendarTimeUriString(nowEpochMs: Long = System.currentTimeMillis()): String =
            "content://com.android.calendar/time/${nowEpochMs.coerceAtLeast(0L)}"

        internal val DOCK_PRIORITY_ROLES: List<DefaultAppRole> = listOf(
            DefaultAppRole.DIALER,
            DefaultAppRole.SMS,
            DefaultAppRole.BROWSER,
            DefaultAppRole.CAMERA,
            DefaultAppRole.GALLERY,
            DefaultAppRole.EMAIL,
        )

        private val KNOWN_OEM_PACKAGES: Map<DefaultAppRole, List<String>> = mapOf(
            DefaultAppRole.DIALER to listOf(
                "com.sh.smart.caller",
                "com.transsion.dialer",
                "com.google.android.dialer",
                "com.samsung.android.dialer",
                "com.miui.dialer",
                "com.oplus.dialer",
                "com.coloros.dialer",
                "com.oneplus.dialer",
                "com.vivo.dialer",
                "com.android.dialer",
            ),
            DefaultAppRole.SMS to listOf(
                "com.transsion.messaging",
                "com.google.android.apps.messaging",
                "com.samsung.android.messaging",
                "com.miui.mms",
                "com.oplus.mms",
                "com.coloros.mms",
                "com.oneplus.mms",
                "com.vivo.message",
                "com.android.mms",
            ),
            DefaultAppRole.BROWSER to listOf(
                "com.transsion.phoenix",
                "com.android.chrome",
                "com.sec.android.app.sbrowser",
                "com.mi.globalbrowser",
                "com.heytap.browser",
                "com.vivo.browser",
                "com.android.browser",
                "org.mozilla.firefox",
                "com.microsoft.emmx",
                "com.brave.browser",
                "com.opera.browser",
                "com.opera.mini.native",
            ),
            DefaultAppRole.CAMERA to listOf(
                "com.transsion.camera",
                "com.google.android.GoogleCamera",
                "com.sec.android.app.camera",
                "com.oplus.camera",
                "com.oppo.camera",
                "com.oneplus.camera",
                "com.vivo.camera",
                "com.android.camera2",
                "com.android.camera",
                "org.codeaurora.snapcam",
                "com.motorola.camera3",
                "com.huawei.camera",
            ),
            DefaultAppRole.CLOCK to listOf(
                "com.transsion.deskclock",
                "com.google.android.deskclock",
                "com.sec.android.app.clockpackage",
                "com.miui.clock",
                "com.coloros.alarmclock",
                "com.oplus.alarmclock",
                "com.oneplus.deskclock",
                "com.vivo.alarmclock",
                "com.android.deskclock",
            ),
            DefaultAppRole.CALENDAR to listOf(
                "com.transsion.calendar",
                "com.google.android.calendar",
                "com.samsung.android.calendar",
                "com.xiaomi.calendar",
                "com.coloros.calendar",
                "com.oplus.calendar",
                "com.bbk.calendar",
                "com.vivo.calendar",
                "com.android.calendar",
            ),
            DefaultAppRole.GALLERY to listOf(
                "com.gallery20",
                "com.transsion.gallery",
                "com.google.android.apps.photos",
                "com.sec.android.gallery3d",
                "com.miui.gallery",
                "com.oplus.gallery3d",
                "com.coloros.gallery3d",
                "com.oneplus.gallery",
                "com.vivo.gallery",
                "com.android.gallery3d",
            ),
            DefaultAppRole.CONTACTS to listOf(
                "com.transsion.contacts",
                "com.google.android.contacts",
                "com.samsung.android.app.contacts",
                "com.oplus.contacts",
                "com.vivo.contacts",
                "com.android.contacts",
            ),
            DefaultAppRole.EMAIL to listOf(
                "com.google.android.gm",
                "com.samsung.android.email.provider",
                "com.transsion.email",
                "com.xiaomi.email",
                "com.microsoft.office.outlook",
                "com.android.email",
            ),
            DefaultAppRole.CALCULATOR to listOf(
                "com.transsion.calculator",
                "com.google.android.calculator",
                "com.sec.android.app.popupcalculator",
                "com.miui.calculator",
                "com.coloros.calculator",
                "com.oneplus.calculator",
                "com.vivo.calculator",
                "com.android.calculator2",
            ),
        )

        private val ROLE_KEYWORDS: Map<DefaultAppRole, List<String>> = mapOf(
            DefaultAppRole.DIALER to listOf("caller", "dialer", "phone"),
            DefaultAppRole.SMS to listOf("messaging", "mms", "messages", ".sms"),
            DefaultAppRole.BROWSER to listOf("phoenix", "browser", "chrome", "firefox"),
            DefaultAppRole.CAMERA to listOf("camera", "snapcam"),
            DefaultAppRole.CLOCK to listOf("deskclock", "alarmclock", "clock"),
            DefaultAppRole.CALENDAR to listOf("calendar"),
            DefaultAppRole.GALLERY to listOf("gallery", "photos"),
            DefaultAppRole.CONTACTS to listOf("contacts", "phonebook"),
            DefaultAppRole.EMAIL to listOf("gmail", "email", "mail", "outlook"),
            DefaultAppRole.CALCULATOR to listOf("calculator", "calc"),
        )

        private val CANONICAL_ICON_PACK_ALIASES_BY_ROLE: Map<DefaultAppRole, List<String>> = mapOf(
            DefaultAppRole.DIALER to listOf(
                "com.google.android.dialer",
                "com.android.dialer",
                "com.android.phone",
                "com.samsung.android.dialer",
            ),
            DefaultAppRole.SMS to listOf(
                "com.google.android.apps.messaging",
                "com.android.mms",
                "com.samsung.android.messaging",
            ),
            DefaultAppRole.BROWSER to listOf(
                "com.android.chrome",
                "com.android.browser",
                "com.sec.android.app.sbrowser",
                "org.mozilla.firefox",
            ),
            DefaultAppRole.CAMERA to listOf(
                "com.google.android.GoogleCamera",
                "com.android.camera2",
                "com.android.camera",
                "com.sec.android.app.camera",
            ),
            DefaultAppRole.CLOCK to listOf(
                "com.google.android.deskclock",
                "com.android.deskclock",
                "com.sec.android.app.clockpackage",
            ),
            DefaultAppRole.CALENDAR to listOf(
                "com.google.android.calendar",
                "com.android.calendar",
                "com.samsung.android.calendar",
            ),
            DefaultAppRole.GALLERY to listOf(
                "com.google.android.apps.photos",
                "com.android.gallery3d",
                "com.sec.android.gallery3d",
            ),
            DefaultAppRole.CONTACTS to listOf(
                "com.google.android.contacts",
                "com.android.contacts",
                "com.samsung.android.app.contacts",
            ),
            DefaultAppRole.EMAIL to listOf(
                "com.google.android.gm",
                "com.android.email",
                "com.microsoft.office.outlook",
            ),
            DefaultAppRole.CALCULATOR to listOf(
                "com.google.android.calculator",
                "com.android.calculator2",
                "com.sec.android.app.popupcalculator",
            ),
        )

        private val EXTRA_UTILITY_ALIASES: Map<String, List<String>> = buildMap {
            val fileAliases = listOf("com.google.android.apps.nbu.files", "com.android.documentsui", "com.sec.android.app.myfiles")
            listOf(
                "com.transsion.filemanagerx",
                "com.sec.android.app.myfiles",
                "com.mi.android.globalfileexplorer",
                "com.coloros.filemanager",
                "com.oplus.filemanager",
                "com.oneplus.filemanager",
                "com.vivo.filemanager",
            ).forEach { put(it, fileAliases) }

            val recorderAliases = listOf("com.google.android.apps.recorder", "com.android.soundrecorder")
            listOf(
                "com.transsion.soundrecorder",
                "com.sec.android.app.voicenote",
                "com.coloros.soundrecorder",
                "com.oneplus.soundrecorder",
                "com.vivo.soundrecorder",
            ).forEach { put(it, recorderAliases) }

            val notesAliases = listOf("com.google.android.keep", "com.samsung.android.app.notes")
            listOf(
                "com.transsion.notes",
                "com.miui.notes",
                "com.vivo.notes",
            ).forEach { put(it, notesAliases) }
        }

        private val PACKAGE_TO_ROLE: Map<String, DefaultAppRole> = buildMap {
            for ((role, packages) in KNOWN_OEM_PACKAGES) {
                for (pkg in packages) {
                    put(pkg.lowercase(Locale.ROOT), role)
                }
            }
        }

        internal fun isSystemResolverPackage(packageName: String?): Boolean {
            if (packageName.isNullOrBlank()) return true
            val lower = packageName.lowercase(Locale.ROOT)
            return lower == "android" ||
                lower == "com.android.intentresolver" ||
                lower == "com.google.android.intentresolver" ||
                lower.endsWith(".intentresolver") ||
                lower.startsWith("com.android.internal.")
        }

        internal fun findBestInstalledEntryForPackage(
            packageName: String?,
            visibleApps: List<AppEntry>,
        ): AppEntry? {
            if (packageName.isNullOrBlank() || isSystemResolverPackage(packageName)) return null
            val matches = visibleApps.filter { it.key.packageName.equals(packageName, ignoreCase = true) }
            if (matches.isEmpty()) return null
            return matches.firstOrNull { it.profileBadge == ProfileBadge.PERSONAL && it.key.userSerial == 0L }
                ?: matches.firstOrNull { it.profileBadge == ProfileBadge.PERSONAL }
                ?: matches.first()
        }

        internal fun matchInstalledPackage(
            packageName: String?,
            visibleApps: List<AppEntry>,
        ): ComponentKey? = findBestInstalledEntryForPackage(packageName, visibleApps)?.key

        internal fun matchInstalledComponent(
            packageName: String?,
            activityClass: String?,
            visibleApps: List<AppEntry>,
        ): ComponentKey? {
            if (packageName.isNullOrBlank() || isSystemResolverPackage(packageName)) return null
            if (!activityClass.isNullOrBlank()) {
                val exactMatches = visibleApps.filter {
                    it.key.packageName.equals(packageName, ignoreCase = true) &&
                        it.key.activityClass == activityClass
                }
                if (exactMatches.isNotEmpty()) {
                    return (exactMatches.firstOrNull { it.profileBadge == ProfileBadge.PERSONAL && it.key.userSerial == 0L }
                        ?: exactMatches.first()).key
                }
            }
            return matchInstalledPackage(packageName, visibleApps)
        }

        internal fun resolveFallbackForRole(
            role: DefaultAppRole,
            visibleApps: List<AppEntry>,
        ): ComponentKey? {
            if (visibleApps.isEmpty()) return null
            // 1. Exact OEM / AOSP / Google package table
            for (knownPkg in KNOWN_OEM_PACKAGES[role].orEmpty()) {
                matchInstalledPackage(knownPkg, visibleApps)?.let { return it }
            }
            // 2. Keyword heuristic fallback (preferring personal profile & system apps)
            val keywords = ROLE_KEYWORDS[role].orEmpty()
            for (keyword in keywords) {
                val matches = visibleApps.filter { app ->
                    val pkg = app.key.packageName.lowercase(Locale.ROOT)
                    when {
                        role == DefaultAppRole.DIALER && (
                            pkg.contains("phonemaster") ||
                                pkg.contains("phonemanager") ||
                                pkg.contains("headphone") ||
                                pkg.contains("earphone") ||
                                pkg.contains("microphone")
                            ) -> false
                        role == DefaultAppRole.EMAIL && pkg.contains("voicemail") -> false
                        else -> pkg.contains(keyword)
                    }
                }
                if (matches.isNotEmpty()) {
                    val best = matches.firstOrNull { it.profileBadge == ProfileBadge.PERSONAL && it.isSystemApp }
                        ?: matches.firstOrNull { it.profileBadge == ProfileBadge.PERSONAL }
                        ?: matches.first()
                    return best.key
                }
            }
            return null
        }

        internal fun canonicalAliasesForRole(role: DefaultAppRole, excludePkgLower: String): List<String> {
            return CANONICAL_ICON_PACK_ALIASES_BY_ROLE[role]
                .orEmpty()
                .filterNot { it.lowercase(Locale.ROOT) == excludePkgLower }
                .distinct()
        }

        internal fun canonicalIconPackAliasesFor(packageName: String): List<String> {
            val pkgLower = packageName.trim().lowercase(Locale.ROOT)
            if (pkgLower.isEmpty()) return emptyList()
            PACKAGE_TO_ROLE[pkgLower]?.let { role ->
                return canonicalAliasesForRole(role, pkgLower)
            }
            EXTRA_UTILITY_ALIASES[pkgLower]?.let { aliases ->
                return aliases.filterNot { it.lowercase(Locale.ROOT) == pkgLower }.distinct()
            }
            return emptyList()
        }
    }
}
