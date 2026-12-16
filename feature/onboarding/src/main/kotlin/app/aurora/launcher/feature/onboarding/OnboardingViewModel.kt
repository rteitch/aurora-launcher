package app.aurora.launcher.feature.onboarding

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aurora.launcher.core.common.AuroraDispatchers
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

data class OnboardingUiState(
    val settings: LauncherSettings = LauncherSettings(),
    val isDefaultHome: Boolean = false,
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settingsRepository: LauncherSettingsRepository,
    private val roleGateway: RoleGateway,
    private val dispatchers: AuroraDispatchers = AuroraDispatchers(),
) : ViewModel() {

    private val isDefaultFlow = MutableStateFlow(false)
    @Volatile
    private var userExplicitlyPickedWallpaper: Boolean = false
    private val completionInFlight = AtomicBoolean(false)
    private var lastObservedOnboardingCompleted: Boolean = false

    init {
        refreshDefaultRoleState()
        viewModelScope.launch {
            settingsRepository.settings
                .map { it.onboardingCompleted }
                .distinctUntilChanged()
                .collect { completed ->
                    if (!completed && lastObservedOnboardingCompleted) {
                        userExplicitlyPickedWallpaper = false
                    }
                    lastObservedOnboardingCompleted = completed
                }
        }
    }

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
        initialValue = OnboardingUiState(),
    )

    fun refreshDefaultRoleState() {
        viewModelScope.launch {
            isDefaultFlow.value = withContext(dispatchers.io) {
                roleGateway.isDefaultHomeLauncher()
            }
        }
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
        if (!completionInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val current = settingsRepository.currentSettingsOrNull()
                    ?: settingsRepository.settings.first()
                if (current.onboardingCompleted) return@launch
                isDefaultFlow.value = withContext(dispatchers.io) {
                    roleGateway.isDefaultHomeLauncher()
                }
                settingsRepository.updateSettings { cur ->
                    cur.copy(
                        onboardingCompleted = true,
                        showBottomSearchPill = true,
                    )
                }
                onDone()
            } finally {
                completionInFlight.set(false)
            }
        }
    }
}
