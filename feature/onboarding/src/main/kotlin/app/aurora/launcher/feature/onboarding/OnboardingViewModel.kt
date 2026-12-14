package app.aurora.launcher.feature.onboarding

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aurora.launcher.core.data.repository.LauncherSettingsRepository
import app.aurora.launcher.core.model.GridPreset
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.ThemeMode
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.platform.RoleGateway
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val settings: LauncherSettings = LauncherSettings(),
    val isDefaultHome: Boolean = false,
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settingsRepository: LauncherSettingsRepository,
    private val roleGateway: RoleGateway,
) : ViewModel() {

    private val isDefaultFlow = MutableStateFlow(roleGateway.isDefaultHomeLauncher())
    private var userExplicitlyPickedWallpaper: Boolean = false
    private var completionDispatched: Boolean = false

    val uiState: StateFlow<OnboardingUiState> = combine(
        settingsRepository.settings,
        isDefaultFlow,
    ) { settings, isDefault ->
        OnboardingUiState(
            settings = settings,
            isDefaultHome = isDefault,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = OnboardingUiState(isDefaultHome = roleGateway.isDefaultHomeLauncher()),
    )

    fun refreshDefaultRoleState() {
        isDefaultFlow.value = roleGateway.isDefaultHomeLauncher()
    }

    fun buildRequestRoleIntent(): Intent? = roleGateway.createRequestDefaultHomeIntent()

    fun selectTheme(mode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.updateSettings { cur ->
                val canAutoPairWallpaper = !userExplicitlyPickedWallpaper &&
                    cur.customWallpaperPath == null &&
                    (
                        cur.wallpaperStyle == WallpaperStyle.BOREALIS_TWILIGHT ||
                            cur.wallpaperStyle == WallpaperStyle.IVORY_MIST
                        )
                val nextWallpaper = if (canAutoPairWallpaper) {
                    when (mode) {
                        ThemeMode.LIGHT -> WallpaperStyle.IVORY_MIST
                        ThemeMode.DARK, ThemeMode.SYSTEM -> WallpaperStyle.BOREALIS_TWILIGHT
                    }
                } else {
                    cur.wallpaperStyle
                }
                cur.copy(
                    themeMode = mode,
                    wallpaperStyle = nextWallpaper,
                )
            }
        }
    }

    fun selectHomeLayoutStyle(style: HomeLayoutStyle) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(homeLayoutStyle = style) }
        }
    }

    fun selectWallpaperStyle(style: WallpaperStyle) {
        userExplicitlyPickedWallpaper = true
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(wallpaperStyle = style) }
        }
    }

    fun selectGridPreset(preset: GridPreset) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(gridPreset = preset) }
        }
    }

    fun completeOnboarding(onDone: () -> Unit) {
        if (completionDispatched) return
        completionDispatched = true
        viewModelScope.launch {
            try {
                refreshDefaultRoleState()
                settingsRepository.updateSettings { cur ->
                    cur.copy(
                        onboardingCompleted = true,
                        showBottomSearchPill = true,
                    )
                }
                onDone()
            } catch (t: Throwable) {
                completionDispatched = false
                throw t
            }
        }
    }
}
