package app.aurora.launcher.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class OemAppLibraryClassifierTest {

    @Test
    fun `classifies Transsion Tecno Infinix and itel OEM packages accurately`() {
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.sh.smart.caller"))
        assertEquals(LibraryGroup.PHOTO_VIDEO, AppLibraryClassifier.classify("com.transsion.camera"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.transsion.phoenix"))
        assertEquals(LibraryGroup.SOCIAL, AppLibraryClassifier.classify("com.transsion.messaging"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.transsion.deskclock"))
        assertEquals(LibraryGroup.PRODUCTIVITY_FINANCE, AppLibraryClassifier.classify("com.transsion.calendar"))
        assertEquals(LibraryGroup.SOCIAL, AppLibraryClassifier.classify("com.transsion.contacts"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.transsion.filemanagerx"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.transsion.calculator"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.transsion.soundrecorder"))
        assertEquals(LibraryGroup.ENTERTAINMENT, AppLibraryClassifier.classify("com.transsion.magicshow"))
        assertEquals(LibraryGroup.PHOTO_VIDEO, AppLibraryClassifier.classify("com.gallery20"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.palmstore.app"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.itel.assistant"))
        assertEquals(LibraryGroup.PHOTO_VIDEO, AppLibraryClassifier.classify("com.itel.camera"))
    }

    @Test
    fun `classifies Samsung Xiaomi Oppo OnePlus and Vivo OEM default apps accurately`() {
        // Samsung One UI
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.samsung.android.dialer"))
        assertEquals(LibraryGroup.SOCIAL, AppLibraryClassifier.classify("com.samsung.android.messaging"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.sec.android.app.sbrowser"))
        assertEquals(LibraryGroup.PHOTO_VIDEO, AppLibraryClassifier.classify("com.sec.android.app.camera"))
        assertEquals(LibraryGroup.PHOTO_VIDEO, AppLibraryClassifier.classify("com.sec.android.gallery3d"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.sec.android.app.clockpackage"))
        assertEquals(LibraryGroup.PRODUCTIVITY_FINANCE, AppLibraryClassifier.classify("com.samsung.android.calendar"))

        // Xiaomi HyperOS / MIUI
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.miui.dialer"))
        assertEquals(LibraryGroup.SOCIAL, AppLibraryClassifier.classify("com.miui.mms"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.mi.globalbrowser"))
        assertEquals(LibraryGroup.PHOTO_VIDEO, AppLibraryClassifier.classify("com.miui.gallery"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.miui.clock"))
        assertEquals(LibraryGroup.PRODUCTIVITY_FINANCE, AppLibraryClassifier.classify("com.xiaomi.calendar"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.mi.android.globalFileexplorer"))

        // Oppo / OnePlus / Realme
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.oplus.dialer"))
        assertEquals(LibraryGroup.PHOTO_VIDEO, AppLibraryClassifier.classify("com.oplus.camera"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.heytap.browser"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.coloros.alarmclock"))

        // Vivo
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.vivo.dialer"))
        assertEquals(LibraryGroup.SOCIAL, AppLibraryClassifier.classify("com.vivo.message"))
        assertEquals(LibraryGroup.PHOTO_VIDEO, AppLibraryClassifier.classify("com.vivo.camera"))
        assertEquals(LibraryGroup.PHOTO_VIDEO, AppLibraryClassifier.classify("com.vivo.gallery"))
    }
}
