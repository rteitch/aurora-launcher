package app.aurora.launcher.core.platform

import android.app.ActivityManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.UserHandle
import android.os.UserManager
import android.util.DisplayMetrics
import android.util.LruCache
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.RemoteViews
import android.widget.TextView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.common.safeSystemCall
import app.aurora.launcher.core.model.AuroraBuiltInWidget
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.WidgetProviderCandidate
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil
import kotlin.math.max

object WidgetSpanCalculator {
    // Standard Android launcher cell formula: 70dp per cell minus 30dp margin allowance.
    fun dpToCells(dp: Int, maxCells: Int): Int {
        if (dp <= 0) return 1
        return ceil((dp + 30.0) / 70.0).toInt().coerceIn(1, max(1, maxCells))
    }
}

internal class WidgetLongPressTouchTracker(
    private val touchSlopSq: Float,
    private val longPressTimeoutMs: Long,
    private val scheduleRunnable: (Runnable, Long) -> Unit,
    private val cancelRunnable: (Runnable) -> Unit,
    private val canTriggerLongPress: () -> Boolean,
    private val onLongPressTriggered: () -> Unit,
) {
    var dragFrozen: Boolean = false
        private set
    var hasPendingLongPress: Boolean = false
        private set
    var longPressTriggered: Boolean = false
        private set
    private var downX: Float = 0f
    private var downY: Float = 0f
    private var hasListener: Boolean = false

    val longPressRunnable: Runnable = Runnable {
        if (!dragFrozen && hasPendingLongPress && canTriggerLongPress()) {
            hasPendingLongPress = false
            longPressTriggered = true
            onLongPressTriggered()
        }
    }

    fun setDragFrozen(frozen: Boolean) {
        dragFrozen = frozen
        if (frozen) {
            cancelPendingLongPress()
        }
    }

    fun setHasListener(enabled: Boolean) {
        hasListener = enabled
        if (!enabled) {
            cancelPendingLongPress()
            longPressTriggered = false
        }
    }

    fun cancelPendingLongPress() {
        if (hasPendingLongPress) {
            cancelRunnable(longPressRunnable)
            hasPendingLongPress = false
        }
    }

    fun resetOnDetach() {
        cancelPendingLongPress()
        longPressTriggered = false
    }

    fun onInterceptTouchEvent(actionMasked: Int, x: Float, y: Float): Boolean {
        if (dragFrozen) {
            cancelPendingLongPress()
            return true
        }
        if (hasListener) {
            when (actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    longPressTriggered = false
                    cancelPendingLongPress()
                    downX = x
                    downY = y
                    hasPendingLongPress = true
                    scheduleRunnable(longPressRunnable, longPressTimeoutMs)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (hasPendingLongPress) {
                        val dx = x - downX
                        val dy = y - downY
                        if (dx * dx + dy * dy > touchSlopSq) {
                            cancelPendingLongPress()
                        }
                    }
                }
                MotionEvent.ACTION_POINTER_DOWN,
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    cancelPendingLongPress()
                    if (longPressTriggered) {
                        longPressTriggered = false
                        return true
                    }
                }
            }
            if (longPressTriggered) {
                return true
            }
        }
        return false
    }

    fun onDispatchTouchEventResult(actionMasked: Int, handled: Boolean) {
        if (actionMasked == MotionEvent.ACTION_DOWN && !handled) {
            cancelPendingLongPress()
        }
    }

    fun onTouchEvent(actionMasked: Int?): Boolean {
        if (longPressTriggered) {
            if (actionMasked == MotionEvent.ACTION_UP || actionMasked == MotionEvent.ACTION_CANCEL) {
                longPressTriggered = false
            }
            return true
        }
        return false
    }
}

class SafeAppWidgetHostView(
    context: Context,
    private val errorLabel: String,
) : AppWidgetHostView(context) {

    private var onLongPress: (() -> Unit)? = null

    private val touchSlopSq: Float by lazy(LazyThreadSafetyMode.NONE) {
        val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
        slop * slop
    }

    private val longPressTimeoutMs: Long by lazy(LazyThreadSafetyMode.NONE) {
        ViewConfiguration.getLongPressTimeout().toLong().coerceAtLeast(300L)
    }

    private val touchTracker: WidgetLongPressTouchTracker by lazy(LazyThreadSafetyMode.NONE) {
        WidgetLongPressTouchTracker(
            touchSlopSq = touchSlopSq,
            longPressTimeoutMs = longPressTimeoutMs,
            scheduleRunnable = { r, delayMs -> postDelayed(r, delayMs) },
            cancelRunnable = { r -> removeCallbacks(r) },
            canTriggerLongPress = { parent != null && isAttachedToWindow },
            onLongPressTriggered = {
                safeSystemCall { performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
                onLongPress?.invoke()
            },
        )
    }

    fun setDragFrozen(frozen: Boolean) {
        touchTracker.setDragFrozen(frozen)
    }

    fun setOnLongPressListener(listener: (() -> Unit)?) {
        onLongPress = listener
        touchTracker.setHasListener(listener != null)
    }

    override fun cancelLongPress() {
        touchTracker.cancelPendingLongPress()
        super.cancelLongPress()
    }

    override fun onDetachedFromWindow() {
        touchTracker.resetOnDetach()
        super.onDetachedFromWindow()
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        val handled = super.dispatchTouchEvent(ev)
        if (ev != null) {
            touchTracker.onDispatchTouchEventResult(ev.actionMasked, handled)
        }
        return handled
    }

    // Intercept drags so RemoteViews do not steal gestures; keep long-press detection for Edit Mode.
    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean {
        if (touchTracker.dragFrozen) {
            touchTracker.cancelPendingLongPress()
            return true
        }
        val event = ev ?: return super.onInterceptTouchEvent(ev)
        if (touchTracker.onInterceptTouchEvent(event.actionMasked, event.x, event.y)) {
            return true
        }
        return super.onInterceptTouchEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean {
        if (touchTracker.onTouchEvent(event?.actionMasked)) {
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun updateAppWidget(remoteViews: RemoteViews?) {
        try {
            super.updateAppWidget(remoteViews)
        } catch (_: Throwable) {
            super.updateAppWidget(null)
        }
    }

    private var isDarkModeOverride: Boolean? = null
    private var lastErrorViewRef: WeakReference<TextView>? = null

    private fun resolveEffectiveErrorIsDark(): Boolean =
        isDarkModeOverride
            ?: ((resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES)

    private fun applyErrorViewTheme(view: TextView, isDark: Boolean) {
        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()
        val fillColor = if (isDark) "#1D2432" else "#EAE8E0"
        val borderColor = if (isDark) "#6E7D94" else "#6E7B8B"
        val textColor = if (isDark) "#F1F5FA" else "#11161F"
        val backgroundDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 20f * density
            setColor(Color.parseColor(fillColor))
            setStroke((1f * density).toInt().coerceAtLeast(1), Color.parseColor(borderColor))
        }
        view.setTextColor(Color.parseColor(textColor))
        view.setPadding(pad, pad, pad, pad)
        view.background = backgroundDrawable
    }

    fun setErrorTheme(isDark: Boolean) {
        isDarkModeOverride = isDark
        lastErrorViewRef?.get()?.let { existing ->
            applyErrorViewTheme(existing, isDark)
        }
    }

    override fun getErrorView(): View {
        val isDark = resolveEffectiveErrorIsDark()
        return TextView(context).apply {
            text = errorLabel
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            applyErrorViewTheme(this, isDark)
            lastErrorViewRef = WeakReference(this)
        }
    }
}

open class AppWidgetHostManager(
    private val context: Context? = null,
    private val dispatchers: AuroraDispatchers? = null,
) : DefaultLifecycleObserver {

    internal data class WidgetSizeBoundsDp(
        val minWidthDp: Int,
        val minHeightDp: Int,
        val maxWidthDp: Int,
        val maxHeightDp: Int,
        val targetWidthDp: Int,
        val targetHeightDp: Int,
    )

    companion object {
        const val HOST_ID = 1024
        internal const val WIDGET_PREVIEW_FALLBACK_DENSITY = DisplayMetrics.DENSITY_XHIGH
        internal const val HOST_CATEGORY_HOME_SCREEN = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
        internal const val PREVIEW_CACHE_BYTES_NORMAL = 6 * 1024 * 1024
        internal const val PREVIEW_CACHE_BYTES_LOW_RAM = 2 * 1024 * 1024
        internal const val NEGATIVE_PREVIEW_MISS_TTL_MS = 60_000L
        private const val MAX_NEGATIVE_MISS_ENTRIES = 256

        internal fun resolvePreviewCacheMaxBytes(isLowRamDevice: Boolean): Int =
            if (isLowRamDevice) PREVIEW_CACHE_BYTES_LOW_RAM else PREVIEW_CACHE_BYTES_NORMAL

        internal fun resolveWidgetSizeDp(
            spanX: Int,
            spanY: Int,
            widthDp: Int? = null,
            heightDp: Int? = null,
        ): WidgetSizeBoundsDp {
            val safeSpanX = spanX.coerceAtLeast(1)
            val safeSpanY = spanY.coerceAtLeast(1)
            val measuredW = widthDp?.takeIf { it > 0 }?.coerceAtLeast(40)
            val measuredH = heightDp?.takeIf { it > 0 }?.coerceAtLeast(40)
            val minWidth = measuredW ?: (safeSpanX * 70 - 16).coerceAtLeast(40)
            val minHeight = measuredH ?: (safeSpanY * 70 - 16).coerceAtLeast(40)
            val maxWidth = measuredW ?: (safeSpanX * 70).coerceAtLeast(40)
            val maxHeight = measuredH ?: (safeSpanY * 70).coerceAtLeast(40)
            return WidgetSizeBoundsDp(
                minWidthDp = minWidth,
                minHeightDp = minHeight,
                maxWidthDp = maxWidth,
                maxHeightDp = maxHeight,
                targetWidthDp = measuredW ?: maxWidth,
                targetHeightDp = measuredH ?: maxHeight,
            )
        }

        internal fun resolveProviderUserSerialSafely(
            profileProvider: () -> UserHandle?,
            serialProvider: (UserHandle) -> Long?,
        ): Long = safeSystemCall {
            val profile = profileProvider() ?: return@safeSystemCall 0L
            serialProvider(profile) ?: 0L
        }.getOrNull() ?: 0L

        internal fun resolveProviderDescriptionSafely(
            descriptionProvider: () -> CharSequence?,
        ): String = safeSystemCall {
            descriptionProvider()?.toString()
        }.getOrNull().orEmpty()

        internal fun <T> matchProviderInfoSafely(
            providers: List<T>,
            target: ComponentKey,
            packageNameOf: (T) -> String?,
            classNameOf: (T) -> String?,
            userSerialOf: (T) -> Long,
        ): T? {
            var componentFallback: T? = null
            for (provider in providers) {
                val pkg = safeSystemCall { packageNameOf(provider) }.getOrNull() ?: continue
                if (pkg != target.packageName) continue
                val cls = safeSystemCall { classNameOf(provider) }.getOrNull() ?: continue
                if (cls != target.activityClass) continue
                if (componentFallback == null) {
                    componentFallback = provider
                }
                val serial = safeSystemCall { userSerialOf(provider) }.getOrNull() ?: 0L
                if (serial == target.userSerial) {
                    return provider
                }
            }
            return componentFallback
        }

        internal fun buildPreviewCacheKey(
            compactKey: String,
            isNightMode: Boolean,
            densityDpi: Int,
        ): String = "preview_${compactKey}_${if (isNightMode) "d" else "l"}_$densityDpi"

        internal fun deduplicateAndSortCandidates(
            candidates: List<WidgetProviderCandidate>,
        ): List<WidgetProviderCandidate> {
            val seen = LinkedHashMap<ComponentKey, WidgetProviderCandidate>()
            for (candidate in candidates) {
                seen.putIfAbsent(candidate.provider, candidate)
            }
            return seen.values.sortedWith(
                compareBy({ it.appLabel.lowercase() }, { it.widgetLabel.lowercase() }),
            )
        }
    }

    private val appWidgetManager: AppWidgetManager? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (context != null) AppWidgetManager.getInstance(context) else null
    }
    private val userManager: UserManager? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        context?.getSystemService(UserManager::class.java)
    }
    private val pendingCreateErrorLabel = ThreadLocal<String?>()

    private val appWidgetHost: AppWidgetHost? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (context != null) {
            object : AppWidgetHost(context, HOST_ID) {
                override fun onCreateView(
                    context: Context,
                    appWidgetId: Int,
                    appWidget: AppWidgetProviderInfo?,
                ): AppWidgetHostView {
                    return SafeAppWidgetHostView(
                        context,
                        errorLabel = pendingCreateErrorLabel.get() ?: defaultErrorLabel,
                    )
                }
            }
        } else {
            null
        }
    }
    private val mainHandler: Handler? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (context != null) Handler(Looper.getMainLooper()) else null
    }

    @Volatile
    private var defaultErrorLabel: String = "Widget unavailable"

    @Volatile
    private var hasActiveWidgets: Boolean = false

    @Volatile
    private var isStarted: Boolean = false

    @Volatile
    private var isListening: Boolean = false

    private val systemCallAttempts = AtomicInteger(0)

    private var pendingStartRunnable: Runnable? = null

    internal fun systemCallAttemptsForTest(): Int = systemCallAttempts.get()

    internal fun hasActiveWidgetsForTest(): Boolean = hasActiveWidgets

    fun setDefaultErrorLabel(label: String) {
        defaultErrorLabel = label
    }

    fun setHasActiveWidgets(hasWidgets: Boolean) {
        if (hasActiveWidgets == hasWidgets) return
        hasActiveWidgets = hasWidgets
        if (hasWidgets && isStarted) {
            scheduleStartListening()
        } else if (!hasWidgets) {
            stopListeningNow()
        }
    }

    private fun scheduleStartListening() {
        if (context == null || !isStarted || !hasActiveWidgets || isListening) return
        if (pendingStartRunnable != null) return
        val handler = mainHandler ?: return
        val runnable = Runnable {
            pendingStartRunnable = null
            if (isStarted && hasActiveWidgets && !isListening) {
                safeSystemCall {
                    appWidgetHost?.startListening()
                    isListening = true
                }
            }
        }
        pendingStartRunnable = runnable
        handler.post(runnable)
    }

    private fun ensureListeningImmediatelyIfStarted() {
        hasActiveWidgets = true
        if (context == null || !isStarted || isListening) return
        pendingStartRunnable?.let { mainHandler?.removeCallbacks(it) }
        pendingStartRunnable = null
        safeSystemCall {
            appWidgetHost?.startListening()
            isListening = true
        }
    }

    private fun stopListeningNow() {
        pendingStartRunnable?.let { mainHandler?.removeCallbacks(it) }
        pendingStartRunnable = null
        if (!isListening) return
        isListening = false
        safeSystemCall { appWidgetHost?.stopListening() }
    }

    override fun onStart(owner: LifecycleOwner) {
        isStarted = true
        if (hasActiveWidgets) {
            scheduleStartListening()
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        isStarted = false
        stopListeningNow()
    }

    fun allocateWidgetId(): Int {
        return safeSystemCall { appWidgetHost?.allocateAppWidgetId() ?: -1 }.getOrNull() ?: -1
    }

    open fun deleteWidgetId(appWidgetId: Int) {
        if (appWidgetId <= 0) return
        systemCallAttempts.incrementAndGet()
        safeSystemCall { appWidgetHost?.deleteAppWidgetId(appWidgetId) }
    }

    open fun releaseUncommittedWidgetId(
        appWidgetId: Int,
        hasRemainingSystemWidgets: Boolean,
    ) {
        deleteWidgetId(appWidgetId)
        if (!hasRemainingSystemWidgets) {
            setHasActiveWidgets(false)
        }
    }

    fun bindWidgetIfAllowed(
        appWidgetId: Int,
        candidate: WidgetProviderCandidate,
    ): Boolean {
        if (appWidgetId <= 0 || AuroraBuiltInWidget.isBuiltIn(candidate.provider)) return false
        systemCallAttempts.incrementAndGet()
        val manager = appWidgetManager ?: return false
        return safeSystemCall {
            val provider = ComponentName(candidate.provider.packageName, candidate.provider.activityClass)
            val handle = userManager?.getUserForSerialNumber(candidate.provider.userSerial)
                ?: android.os.Process.myUserHandle()
            val options = Bundle().apply {
                putInt(
                    AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,
                    HOST_CATEGORY_HOME_SCREEN,
                )
            }
            manager.bindAppWidgetIdIfAllowed(appWidgetId, handle, provider, options)
        }.getOrNull() ?: false
    }

    fun createBindWidgetIntent(
        appWidgetId: Int,
        candidate: WidgetProviderCandidate,
    ): Intent {
        val provider = ComponentName(candidate.provider.packageName, candidate.provider.activityClass)
        val handle = userManager?.getUserForSerialNumber(candidate.provider.userSerial)
            ?: android.os.Process.myUserHandle()
        val options = Bundle().apply {
            putInt(
                AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,
                HOST_CATEGORY_HOME_SCREEN,
            )
        }
        return Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, handle)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, options)
        }
    }

    fun getProviderInfo(appWidgetId: Int): AppWidgetProviderInfo? {
        if (appWidgetId <= 0) return null
        systemCallAttempts.incrementAndGet()
        return safeSystemCall { appWidgetManager?.getAppWidgetInfo(appWidgetId) }.getOrNull()
    }

    fun createConfigurationIntent(appWidgetId: Int): Intent? {
        if (appWidgetId <= 0) return null
        val info = getProviderInfo(appWidgetId) ?: return null
        val configComponent = info.configure ?: return null
        return Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
            component = configComponent
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }
    }

    fun createHostView(
        activityContext: Context,
        appWidgetId: Int,
        errorText: String,
    ): SafeAppWidgetHostView? = createHostViewInternal(activityContext, appWidgetId, errorText)

    internal fun createHostViewInternal(
        activityContext: Context?,
        appWidgetId: Int,
        errorText: String,
    ): SafeAppWidgetHostView? {
        if (appWidgetId <= 0) return null
        ensureListeningImmediatelyIfStarted()
        if (activityContext == null) return null
        val info = getProviderInfo(appWidgetId) ?: return null
        return safeSystemCall {
            systemCallAttempts.incrementAndGet()
            pendingCreateErrorLabel.set(errorText)
            val view = try {
                appWidgetHost?.createView(activityContext, appWidgetId, info)
            } finally {
                pendingCreateErrorLabel.remove()
            }
            (view as? SafeAppWidgetHostView) ?: SafeAppWidgetHostView(activityContext, errorText).apply {
                setAppWidget(appWidgetId, info)
            }
        }.getOrNull()
    }

    fun updateWidgetSize(
        view: AppWidgetHostView?,
        appWidgetId: Int,
        spanX: Int,
        spanY: Int,
        gridSpec: GridSpec,
        widthDp: Int? = null,
        heightDp: Int? = null,
    ) {
        if (appWidgetId <= 0 || view == null) return
        systemCallAttempts.incrementAndGet()
        safeSystemCall {
            val bounds = resolveWidgetSizeDp(
                spanX = spanX,
                spanY = spanY,
                widthDp = widthDp,
                heightDp = heightDp,
            )
            val options = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, bounds.minWidthDp)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, bounds.minHeightDp)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, bounds.maxWidthDp)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, bounds.maxHeightDp)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                view.updateAppWidgetSize(
                    options,
                    listOf(SizeF(bounds.targetWidthDp.toFloat(), bounds.targetHeightDp.toFloat())),
                )
            } else {
                @Suppress("DEPRECATION")
                view.updateAppWidgetSize(
                    options,
                    bounds.minWidthDp,
                    bounds.minHeightDp,
                    bounds.maxWidthDp,
                    bounds.maxHeightDp,
                )
            }
        }
    }

    fun toWidgetCandidate(
        info: AppWidgetProviderInfo,
        gridSpec: GridSpec,
    ): WidgetProviderCandidate? = safeSystemCall {
        val ctx = context ?: return@safeSystemCall null
        val density = ctx.resources.displayMetrics.density.coerceAtLeast(1f)
        val pm = ctx.packageManager
        val providerComp = safeSystemCall { info.provider }.getOrNull() ?: return@safeSystemCall null
        val serial = resolveProviderUserSerialSafely(
            profileProvider = { info.profile },
            serialProvider = { profile -> userManager?.getSerialNumberForUser(profile) },
        )
        val appLabel = safeSystemCall {
            val appInfo = pm.getApplicationInfo(providerComp.packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                safeSystemCall {
                    info.activityInfo?.applicationInfo?.let { pm.getApplicationLabel(it).toString() }
                }.getOrNull()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            ?: safeSystemCall { info.loadLabel(pm)?.toString() }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: providerComp.packageName
        val widgetLabel = safeSystemCall { info.loadLabel(pm)?.toString() }.getOrNull()
            .takeUnless { it.isNullOrBlank() } ?: appLabel
        val description = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            resolveProviderDescriptionSafely { info.loadDescription(ctx) }
        } else {
            ""
        }

        val minWidthDp = (info.minWidth / density).toInt()
        val minHeightDp = (info.minHeight / density).toInt()
        val minResizeWidthDp = (info.minResizeWidth / density).toInt()
        val minResizeHeightDp = (info.minResizeHeight / density).toInt()

        val defaultSpanX = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.targetCellWidth > 0) {
            info.targetCellWidth.coerceIn(1, gridSpec.columns)
        } else {
            WidgetSpanCalculator.dpToCells(minWidthDp, gridSpec.columns)
        }
        val defaultSpanY = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.targetCellHeight > 0) {
            info.targetCellHeight.coerceIn(1, gridSpec.rows)
        } else {
            WidgetSpanCalculator.dpToCells(minHeightDp, gridSpec.rows)
        }

        val canResizeX = (info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL) != 0
        val canResizeY = (info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL) != 0

        val minSpanX = if (canResizeX && minResizeWidthDp > 0) {
            WidgetSpanCalculator.dpToCells(minResizeWidthDp, gridSpec.columns)
        } else {
            defaultSpanX
        }
        val minSpanY = if (canResizeY && minResizeHeightDp > 0) {
            WidgetSpanCalculator.dpToCells(minResizeHeightDp, gridSpec.rows)
        } else {
            defaultSpanY
        }

        val maxSpanX = if (!canResizeX) {
            defaultSpanX
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.maxResizeWidth > 0) {
            WidgetSpanCalculator.dpToCells((info.maxResizeWidth / density).toInt(), gridSpec.columns)
                .coerceAtLeast(defaultSpanX)
        } else {
            gridSpec.columns
        }
        val maxSpanY = if (!canResizeY) {
            defaultSpanY
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.maxResizeHeight > 0) {
            WidgetSpanCalculator.dpToCells((info.maxResizeHeight / density).toInt(), gridSpec.rows)
                .coerceAtLeast(defaultSpanY)
        } else {
            gridSpec.rows
        }

        WidgetProviderCandidate(
            provider = ComponentKey(
                packageName = providerComp.packageName,
                activityClass = providerComp.className,
                userSerial = serial,
            ),
            appLabel = appLabel,
            widgetLabel = widgetLabel,
            description = description,
            defaultSpanX = defaultSpanX,
            defaultSpanY = defaultSpanY,
            minSpanX = minSpanX.coerceAtMost(defaultSpanX),
            minSpanY = minSpanY.coerceAtMost(defaultSpanY),
            maxSpanX = maxSpanX.coerceAtLeast(defaultSpanX),
            maxSpanY = maxSpanY.coerceAtLeast(defaultSpanY),
            hasConfigurationActivity = safeSystemCall { info.configure != null }.getOrNull() ?: false,
        )
    }.getOrNull()

    @Volatile
    private var providerInfoCache: Map<ComponentKey, AppWidgetProviderInfo> = emptyMap()
    private val providerInfoCacheLock = Any()

    private fun queryAllProviderInfos(): List<AppWidgetProviderInfo> {
        val manager = appWidgetManager ?: return emptyList()
        val collected = ArrayList<AppWidgetProviderInfo>()
        val profiles = safeSystemCall { userManager?.userProfiles }.getOrNull().orEmpty()
        for (profile in profiles) {
            val forProfile = safeSystemCall {
                manager.getInstalledProvidersForProfile(profile)
            }.getOrNull().orEmpty()
            collected.addAll(forProfile)
        }
        if (profiles.isEmpty() || collected.isEmpty()) {
            val defaultProviders = safeSystemCall { manager.installedProviders.orEmpty() }
                .getOrNull()
                .orEmpty()
            collected.addAll(defaultProviders)
        }
        return collected
    }

    open suspend fun listInstalledProviders(gridSpec: GridSpec): List<WidgetProviderCandidate> =
        withContext(dispatchers?.io ?: Dispatchers.IO) {
            val providers = queryAllProviderInfos()
            val candidates = ArrayList<WidgetProviderCandidate>(providers.size)
            val nextInfoCache = LinkedHashMap<ComponentKey, AppWidgetProviderInfo>()
            for (info in providers) {
                val candidate = toWidgetCandidate(info, gridSpec) ?: continue
                if (!nextInfoCache.containsKey(candidate.provider)) {
                    nextInfoCache[candidate.provider] = info
                    candidates.add(candidate)
                }
            }
            synchronized(providerInfoCacheLock) {
                providerInfoCache = nextInfoCache
            }
            negativePreviewMisses.clear()
            deduplicateAndSortCandidates(candidates)
        }

    @Volatile
    private var previewCacheInitialized: Boolean = false

    internal fun isPreviewCacheInitializedForTest(): Boolean = previewCacheInitialized

    private val isLowRamDevice: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) {
        safeSystemCall {
            context?.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
        }.getOrNull() ?: false
    }

    private val previewCache: LruCache<String, Bitmap> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        previewCacheInitialized = true
        object : LruCache<String, Bitmap>(resolvePreviewCacheMaxBytes(isLowRamDevice)) {
            override fun sizeOf(key: String, value: Bitmap): Int {
                return value.allocationByteCount.coerceAtLeast(1)
            }
        }
    }

    private val negativePreviewMisses = ConcurrentHashMap<String, Long>()

    private fun nowElapsedMs(): Long =
        safeSystemCall { SystemClock.elapsedRealtime() }.getOrNull() ?: System.currentTimeMillis()

    private fun isNegativeMissCached(cacheKey: String): Boolean {
        val recordedAt = negativePreviewMisses[cacheKey] ?: return false
        val age = nowElapsedMs() - recordedAt
        if (age in 0L..NEGATIVE_PREVIEW_MISS_TTL_MS) {
            return true
        }
        negativePreviewMisses.remove(cacheKey, recordedAt)
        return false
    }

    private fun recordNegativeMiss(cacheKey: String) {
        if (negativePreviewMisses.size >= MAX_NEGATIVE_MISS_ENTRIES) {
            negativePreviewMisses.clear()
        }
        negativePreviewMisses[cacheKey] = nowElapsedMs()
    }

    private fun isolateDrawableForOffMainDraw(drawable: Drawable): Drawable =
        safeSystemCall { drawable.constantState?.newDrawable()?.mutate() ?: drawable.mutate() }
            .getOrNull() ?: drawable

    open fun clearPreviewCache() {
        negativePreviewMisses.clear()
        if (context == null || !previewCacheInitialized) return
        safeSystemCall { previewCache.evictAll() }
    }

    open fun onTrimMemory(level: Int) {
        if (!previewCacheInitialized && negativePreviewMisses.isEmpty()) return
        safeSystemCall {
            val shouldEvict = level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                (isLowRamDevice && level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE)
            if (shouldEvict) {
                clearPreviewCache()
            }
        }
    }

    fun loadWidgetPreview(candidate: WidgetProviderCandidate): Bitmap? {
        if (AuroraBuiltInWidget.isBuiltIn(candidate.provider)) return null
        val ctx = context ?: return null
        val config = ctx.resources.configuration
        val isNight = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val cacheKey = buildPreviewCacheKey(
            compactKey = candidate.provider.asCompactKey(),
            isNightMode = isNight,
            densityDpi = config.densityDpi,
        )
        safeSystemCall { previewCache.get(cacheKey) }.getOrNull()?.let { return it }
        if (isNegativeMissCached(cacheKey)) return null
        val info = providerInfoCache[candidate.provider] ?: run {
            val providers = queryAllProviderInfos()
            val matched = matchProviderInfoSafely(
                providers = providers,
                target = candidate.provider,
                packageNameOf = { it.provider?.packageName },
                classNameOf = { it.provider?.className },
                userSerialOf = { providerInfo ->
                    resolveProviderUserSerialSafely(
                        profileProvider = { providerInfo.profile },
                        serialProvider = { profile -> userManager?.getSerialNumberForUser(profile) },
                    )
                },
            )
            matched?.also { resolved ->
                synchronized(providerInfoCacheLock) {
                    providerInfoCache = providerInfoCache + (candidate.provider to resolved)
                }
            }
        } ?: run {
            recordNegativeMiss(cacheKey)
            return null
        }

        val rawDrawable = safeSystemCall { info.loadPreviewImage(ctx, WIDGET_PREVIEW_FALLBACK_DENSITY) }.getOrNull()
            ?: safeSystemCall { info.loadPreviewImage(ctx, 0) }.getOrNull()
            ?: safeSystemCall { info.loadIcon(ctx, WIDGET_PREVIEW_FALLBACK_DENSITY) }.getOrNull()
            ?: safeSystemCall { info.loadIcon(ctx, 0) }.getOrNull()
            ?: run {
                recordNegativeMiss(cacheKey)
                return null
            }

        val bitmap = safeSystemCall {
            val drawable = isolateDrawableForOffMainDraw(rawDrawable)
            val w = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 280
            val h = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 140
            val scale = minOf(1f, 360f / maxOf(w, h))
            val targetW = (w * scale).toInt().coerceAtLeast(1)
            val targetH = (h * scale).toInt().coerceAtLeast(1)
            val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            drawable.setBounds(0, 0, targetW, targetH)
            drawable.draw(canvas)
            previewCache.put(cacheKey, out)
            negativePreviewMisses.remove(cacheKey)
            out
        }.getOrNull()
        if (bitmap == null) {
            recordNegativeMiss(cacheKey)
        }
        return bitmap
    }

    fun loadWidgetAppIcon(candidate: WidgetProviderCandidate): Bitmap? {
        if (AuroraBuiltInWidget.isBuiltIn(candidate.provider)) return null
        val ctx = context ?: return null
        val cacheKey = "icon_" + candidate.provider.packageName
        safeSystemCall { previewCache.get(cacheKey) }.getOrNull()?.let { return it }
        if (isNegativeMissCached(cacheKey)) return null
        val rawDrawable = safeSystemCall {
            ctx.packageManager.getApplicationIcon(candidate.provider.packageName)
        }.getOrNull() ?: run {
            recordNegativeMiss(cacheKey)
            return null
        }

        val bitmap = safeSystemCall {
            val drawable = isolateDrawableForOffMainDraw(rawDrawable)
            val sizePx = 96
            val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
            previewCache.put(cacheKey, out)
            negativePreviewMisses.remove(cacheKey)
            out
        }.getOrNull()
        if (bitmap == null) {
            recordNegativeMiss(cacheKey)
        }
        return bitmap
    }
}
