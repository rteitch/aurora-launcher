package app.aurora.launcher.core.model

import java.text.Normalizer
import java.util.Locale

data class AppClassificationHints(
    val handlesCameraIntent: Boolean = false,
    val handlesAudioVideoIntent: Boolean = false,
    val handlesBrowserIntent: Boolean = false,
    val handlesMapsIntent: Boolean = false,
    val handlesShoppingIntent: Boolean = false,
)

object AppLibraryClassifier {
    // Mirrors android.content.pm.ApplicationInfo category constants without importing Android SDK
    const val CATEGORY_UNDEFINED: Int = -1
    const val CATEGORY_GAME: Int = 0
    const val CATEGORY_AUDIO: Int = 1
    const val CATEGORY_VIDEO: Int = 2
    const val CATEGORY_IMAGE: Int = 3
    const val CATEGORY_SOCIAL: Int = 4
    const val CATEGORY_NEWS: Int = 5
    const val CATEGORY_MAPS: Int = 6
    const val CATEGORY_PRODUCTIVITY: Int = 7
    const val CATEGORY_ACCESSIBILITY: Int = 8

    private val exactPackageMap: Map<String, LibraryGroup> = mapOf(
        "com.whatsapp" to LibraryGroup.SOCIAL,
        "com.whatsapp.w4b" to LibraryGroup.SOCIAL,
        "org.telegram.messenger" to LibraryGroup.SOCIAL,
        "com.instagram.android" to LibraryGroup.SOCIAL,
        "com.facebook.katana" to LibraryGroup.SOCIAL,
        "com.facebook.orca" to LibraryGroup.SOCIAL,
        "com.twitter.android" to LibraryGroup.SOCIAL,
        "com.discord" to LibraryGroup.SOCIAL,
        "com.linecorp.LGGRTHN" to LibraryGroup.SOCIAL,
        "jp.naver.line.android" to LibraryGroup.SOCIAL,
        "com.google.android.apps.messaging" to LibraryGroup.SOCIAL,
        "com.google.android.dialer" to LibraryGroup.UTILITIES,
        "com.android.dialer" to LibraryGroup.UTILITIES,
        "com.android.contacts" to LibraryGroup.SOCIAL,
        "com.google.android.contacts" to LibraryGroup.SOCIAL,
        "com.google.android.youtube" to LibraryGroup.ENTERTAINMENT,
        "com.spotify.music" to LibraryGroup.ENTERTAINMENT,
        "com.netflix.mediaclient" to LibraryGroup.ENTERTAINMENT,
        "com.zhiliaoapp.musically" to LibraryGroup.ENTERTAINMENT,
        "com.ss.android.ugc.trill" to LibraryGroup.ENTERTAINMENT,
        "com.google.android.apps.photos" to LibraryGroup.PHOTO_VIDEO,
        "com.android.camera" to LibraryGroup.PHOTO_VIDEO,
        "com.android.camera2" to LibraryGroup.PHOTO_VIDEO,
        "com.google.android.GoogleCamera" to LibraryGroup.PHOTO_VIDEO,
        "com.google.android.gm" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.google.android.calendar" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.google.android.apps.docs" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.google.android.keep" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.microsoft.office.outlook" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "id.dana" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "ovo.id" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.bca" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "src.com.bni" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "id.co.bri.brimo" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.shopee.id" to LibraryGroup.SHOPPING,
        "com.tokopedia.tkpd" to LibraryGroup.SHOPPING,
        "com.lazada.android" to LibraryGroup.SHOPPING,
        "blibli.mobile.commerce" to LibraryGroup.SHOPPING,
        "com.gojek.app" to LibraryGroup.TRAVEL,
        "com.grabtaxi.passenger" to LibraryGroup.TRAVEL,
        "com.traveloka.android" to LibraryGroup.TRAVEL,
        "com.google.android.apps.maps" to LibraryGroup.TRAVEL,
        "com.waze" to LibraryGroup.TRAVEL,
        "com.android.settings" to LibraryGroup.UTILITIES,
        "com.android.vending" to LibraryGroup.UTILITIES,
        "com.android.chrome" to LibraryGroup.UTILITIES,
        "org.mozilla.firefox" to LibraryGroup.UTILITIES,
        "com.google.android.calculator" to LibraryGroup.UTILITIES,
        "com.google.android.deskclock" to LibraryGroup.UTILITIES,
        "com.android.deskclock" to LibraryGroup.UTILITIES,
        "com.google.android.apps.nbu.files" to LibraryGroup.UTILITIES,
        // Transsion / Tecno HiOS / Infinix XOS / itel OS defaults
        "com.sh.smart.caller" to LibraryGroup.UTILITIES,
        "com.transsion.dialer" to LibraryGroup.UTILITIES,
        "com.transsion.camera" to LibraryGroup.PHOTO_VIDEO,
        "com.transsion.phoenix" to LibraryGroup.UTILITIES,
        "com.transsion.messaging" to LibraryGroup.SOCIAL,
        "com.transsion.deskclock" to LibraryGroup.UTILITIES,
        "com.transsion.calendar" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.transsion.contacts" to LibraryGroup.SOCIAL,
        "com.transsion.filemanagerx" to LibraryGroup.UTILITIES,
        "com.transsion.calculator" to LibraryGroup.UTILITIES,
        "com.transsion.soundrecorder" to LibraryGroup.UTILITIES,
        "com.transsion.magicshow" to LibraryGroup.ENTERTAINMENT,
        "com.transsion.fmradio" to LibraryGroup.ENTERTAINMENT,
        "com.transsion.email" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.transsion.notes" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.transsion.phonemaster" to LibraryGroup.UTILITIES,
        "com.transsion.compass" to LibraryGroup.UTILITIES,
        "com.transsion.gallery" to LibraryGroup.PHOTO_VIDEO,
        "com.gallery20" to LibraryGroup.PHOTO_VIDEO,
        // Samsung One UI defaults
        "com.samsung.android.dialer" to LibraryGroup.UTILITIES,
        "com.samsung.android.messaging" to LibraryGroup.SOCIAL,
        "com.samsung.android.app.contacts" to LibraryGroup.SOCIAL,
        "com.sec.android.app.sbrowser" to LibraryGroup.UTILITIES,
        "com.sec.android.app.camera" to LibraryGroup.PHOTO_VIDEO,
        "com.sec.android.gallery3d" to LibraryGroup.PHOTO_VIDEO,
        "com.sec.android.app.clockpackage" to LibraryGroup.UTILITIES,
        "com.samsung.android.calendar" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.samsung.android.app.notes" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.samsung.android.email.provider" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.sec.android.app.popupcalculator" to LibraryGroup.UTILITIES,
        "com.sec.android.app.myfiles" to LibraryGroup.UTILITIES,
        "com.sec.android.app.voicenote" to LibraryGroup.UTILITIES,
        "com.sec.android.app.samsungapps" to LibraryGroup.UTILITIES,
        // Xiaomi HyperOS / MIUI defaults
        "com.miui.dialer" to LibraryGroup.UTILITIES,
        "com.miui.mms" to LibraryGroup.SOCIAL,
        "com.android.mms" to LibraryGroup.SOCIAL,
        "com.mi.globalbrowser" to LibraryGroup.UTILITIES,
        "com.miui.gallery" to LibraryGroup.PHOTO_VIDEO,
        "com.miui.clock" to LibraryGroup.UTILITIES,
        "com.xiaomi.calendar" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.miui.notes" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.xiaomi.email" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.miui.calculator" to LibraryGroup.UTILITIES,
        "com.mi.android.globalFileexplorer" to LibraryGroup.UTILITIES,
        "com.miui.player" to LibraryGroup.ENTERTAINMENT,
        "com.miui.videoplayer" to LibraryGroup.ENTERTAINMENT,
        "com.xiaomi.mipicks" to LibraryGroup.UTILITIES,
        // Oppo / OnePlus / Realme (ColorOS / OxygenOS / Oplus) defaults
        "com.oplus.dialer" to LibraryGroup.UTILITIES,
        "com.coloros.dialer" to LibraryGroup.UTILITIES,
        "com.oneplus.dialer" to LibraryGroup.UTILITIES,
        "com.oplus.mms" to LibraryGroup.SOCIAL,
        "com.coloros.mms" to LibraryGroup.SOCIAL,
        "com.oneplus.mms" to LibraryGroup.SOCIAL,
        "com.oplus.contacts" to LibraryGroup.SOCIAL,
        "com.heytap.browser" to LibraryGroup.UTILITIES,
        "com.oplus.camera" to LibraryGroup.PHOTO_VIDEO,
        "com.oppo.camera" to LibraryGroup.PHOTO_VIDEO,
        "com.oneplus.camera" to LibraryGroup.PHOTO_VIDEO,
        "com.oplus.gallery3d" to LibraryGroup.PHOTO_VIDEO,
        "com.coloros.gallery3d" to LibraryGroup.PHOTO_VIDEO,
        "com.oneplus.gallery" to LibraryGroup.PHOTO_VIDEO,
        "com.coloros.alarmclock" to LibraryGroup.UTILITIES,
        "com.oplus.alarmclock" to LibraryGroup.UTILITIES,
        "com.oneplus.deskclock" to LibraryGroup.UTILITIES,
        "com.coloros.calendar" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.oplus.calendar" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.coloros.calculator" to LibraryGroup.UTILITIES,
        "com.oneplus.calculator" to LibraryGroup.UTILITIES,
        "com.coloros.filemanager" to LibraryGroup.UTILITIES,
        "com.oplus.filemanager" to LibraryGroup.UTILITIES,
        "com.oneplus.filemanager" to LibraryGroup.UTILITIES,
        "com.coloros.soundrecorder" to LibraryGroup.UTILITIES,
        "com.oneplus.soundrecorder" to LibraryGroup.UTILITIES,
        // Vivo FuntouchOS / OriginOS defaults
        "com.vivo.dialer" to LibraryGroup.UTILITIES,
        "com.vivo.message" to LibraryGroup.SOCIAL,
        "com.vivo.contacts" to LibraryGroup.SOCIAL,
        "com.vivo.browser" to LibraryGroup.UTILITIES,
        "com.vivo.camera" to LibraryGroup.PHOTO_VIDEO,
        "com.vivo.gallery" to LibraryGroup.PHOTO_VIDEO,
        "com.vivo.alarmclock" to LibraryGroup.UTILITIES,
        "com.bbk.calendar" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.vivo.calendar" to LibraryGroup.PRODUCTIVITY_FINANCE,
        "com.vivo.calculator" to LibraryGroup.UTILITIES,
        "com.vivo.filemanager" to LibraryGroup.UTILITIES,
        "com.vivo.soundrecorder" to LibraryGroup.UTILITIES,
        "com.vivo.notes" to LibraryGroup.PRODUCTIVITY_FINANCE,
    )

    private val exactPackageMapLower: Map<String, LibraryGroup> = exactPackageMap.entries.associate { (pkg, group) ->
        pkg.lowercase(Locale.ROOT) to group
    }

    fun classify(
        packageName: String,
        userOverride: LibraryGroup? = null,
        systemCategory: Int? = null,
        hints: AppClassificationHints = AppClassificationHints(),
    ): LibraryGroup {
        if (userOverride != null) return userOverride

        val normalizedPkg = packageName.lowercase(Locale.ROOT)
        (exactPackageMap[packageName] ?: exactPackageMapLower[normalizedPkg])?.let { return it }

        when (systemCategory) {
            CATEGORY_GAME -> return LibraryGroup.GAMES
            CATEGORY_SOCIAL -> return LibraryGroup.SOCIAL
            CATEGORY_AUDIO, CATEGORY_VIDEO, CATEGORY_NEWS -> return LibraryGroup.ENTERTAINMENT
            CATEGORY_IMAGE -> return LibraryGroup.PHOTO_VIDEO
            CATEGORY_MAPS -> return LibraryGroup.TRAVEL
            CATEGORY_PRODUCTIVITY -> return LibraryGroup.PRODUCTIVITY_FINANCE
            CATEGORY_ACCESSIBILITY -> return LibraryGroup.UTILITIES
        }

        val segments = normalizedPkg.split('.', '_', '-')
        val hasStoreSegment = segments.any { seg ->
            seg == "store" || seg == "stores" || seg == "storefront" || seg == "onlinestore"
        }
        val hasFileSegment = segments.any { seg ->
            seg == "file" || seg == "files" || seg == "myfiles" ||
                seg.startsWith("file") || seg.contains("filemanager") || seg.contains("fileexplorer")
        }

        when {
            normalizedPkg.contains(".game") || normalizedPkg.startsWith("com.supercell.") ||
                normalizedPkg.startsWith("com.roblox.") || normalizedPkg.startsWith("com.mihoyo.") ->
                return LibraryGroup.GAMES

            normalizedPkg.contains("camera") || normalizedPkg.contains("gallery") ||
                normalizedPkg.contains("photo") || normalizedPkg.contains("videoeditor") ->
                return LibraryGroup.PHOTO_VIDEO

            normalizedPkg.contains("bank") || normalizedPkg.contains("wallet") ||
                normalizedPkg.contains("finance") || normalizedPkg.contains("notes") ||
                normalizedPkg.contains("calendar") || normalizedPkg.contains("office") ||
                normalizedPkg.contains("mail") ->
                return LibraryGroup.PRODUCTIVITY_FINANCE

            normalizedPkg == "com.palmstore" || normalizedPkg.startsWith("com.palmstore.") ->
                return LibraryGroup.UTILITIES

            normalizedPkg.contains("shop") || (hasStoreSegment && !normalizedPkg.contains("vending")) ||
                normalizedPkg.contains("ecommerce") ->
                return LibraryGroup.SHOPPING

            normalizedPkg.contains("maps") || normalizedPkg.contains("transit") ||
                normalizedPkg.contains("flight") || normalizedPkg.contains("travel") ->
                return LibraryGroup.TRAVEL

            normalizedPkg.contains("music") || normalizedPkg.contains("player") ||
                normalizedPkg.contains("podcast") || normalizedPkg.contains("radio") ->
                return LibraryGroup.ENTERTAINMENT

            normalizedPkg.contains("chat") || normalizedPkg.contains("messenger") ||
                normalizedPkg.contains("messaging") || normalizedPkg.contains("contacts") ||
                normalizedPkg.endsWith(".mms") || normalizedPkg.contains("social") ->
                return LibraryGroup.SOCIAL

            normalizedPkg.contains("settings") || normalizedPkg.contains("calculator") ||
                normalizedPkg.contains("clock") || hasFileSegment ||
                normalizedPkg.contains("browser") || normalizedPkg.contains("chrome") ||
                normalizedPkg.contains("dialer") || normalizedPkg.contains("caller") ||
                normalizedPkg.contains("recorder") || normalizedPkg.startsWith("com.itel.") ->
                return LibraryGroup.UTILITIES
        }

        return when {
            hints.handlesCameraIntent -> LibraryGroup.PHOTO_VIDEO
            hints.handlesMapsIntent -> LibraryGroup.TRAVEL
            hints.handlesShoppingIntent -> LibraryGroup.SHOPPING
            hints.handlesAudioVideoIntent -> LibraryGroup.ENTERTAINMENT
            hints.handlesBrowserIntent -> LibraryGroup.UTILITIES
            else -> LibraryGroup.OTHER
        }
    }

    fun suggestFolderGroup(
        firstPackage: String,
        secondPackage: String,
        firstCategory: Int? = null,
        secondCategory: Int? = null,
    ): LibraryGroup? {
        val group1 = classify(firstPackage, systemCategory = firstCategory)
        val group2 = classify(secondPackage, systemCategory = secondCategory)
        val validGroups = setOf(
            LibraryGroup.SOCIAL,
            LibraryGroup.PRODUCTIVITY_FINANCE,
            LibraryGroup.ENTERTAINMENT,
            LibraryGroup.PHOTO_VIDEO,
            LibraryGroup.UTILITIES,
            LibraryGroup.GAMES,
            LibraryGroup.SHOPPING,
            LibraryGroup.TRAVEL,
        )
        if (group1 == group2 && group1 in validGroups) {
            return group1
        }
        if (group1 in validGroups && group2 !in validGroups) {
            return group1
        }
        if (group2 in validGroups && group1 !in validGroups) {
            return group2
        }
        return null
    }

    /**
     * Normalizes Unicode diacritics and leading punctuation/emoji so app lists sort and group reliably (E33).
     */
    fun buildSortKey(label: String, locale: Locale = Locale.getDefault()): String {
        val decomposed = Normalizer.normalize(label.trim(), Normalizer.Form.NFKD)
        val withoutMarks = DIACRITICS_REGEX.replace(decomposed, "")
        val strippedLeadingSymbols = withoutMarks.dropWhile { ch ->
            !Character.isLetterOrDigit(ch)
        }
        val effective = strippedLeadingSymbols.ifEmpty { withoutMarks }
        return effective.lowercase(locale)
    }

    fun sectionInitial(label: String, locale: Locale = Locale.getDefault()): String {
        val key = buildSortKey(label, locale)
        val first = key.firstOrNull() ?: return "#"
        val upper = when (first) {
            '\u0131' -> 'I'
            else -> first.uppercaseChar()
        }
        return if (upper in 'A'..'Z') {
            upper.toString()
        } else {
            "#"
        }
    }

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
}
