package app.aurora.launcher

import android.app.Application
import app.aurora.launcher.core.data.repository.BackupRepository
import app.aurora.launcher.feature.widgets.evictWidgetPhotoBitmapCache
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class AuroraApplication : Application() {

    @Inject
    lateinit var backupRepository: BackupRepository

    override fun onCreate() {
        super.onCreate()
        backupRepository.setAdditionalWipeCallback {
            evictWidgetPhotoBitmapCache()
        }
    }
}
