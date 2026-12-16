package app.aurora.launcher.core.platform

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.DisplayMetrics
import androidx.core.content.res.ResourcesCompat
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.common.safeSystemCall
import app.aurora.launcher.core.model.ComponentKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class IconPackCandidate(
    val packageName: String,
    val label: String,
)

internal data class ParsedAppFilter(
    val componentMapping: Map<String, String>,
    val packagePrefixIndex: Map<String, String>,
)

internal object IconPackXmlParser {
    private val componentRegex = Regex("""ComponentInfo\{([^/]+)/([^}]+)\}""")

    fun parseComponentAttr(componentAttr: String?): Pair<String, String>? {
        if (componentAttr.isNullOrBlank()) return null
        val match = componentRegex.find(componentAttr) ?: return null
        val pkg = match.groupValues[1].trim()
        val rawCls = match.groupValues[2].trim()
        if (pkg.isEmpty() || rawCls.isEmpty()) return null
        val fullCls = if (rawCls.startsWith(".")) "$pkg$rawCls" else rawCls
        return pkg to fullCls
    }

    fun parseAppFilterWithIndex(parser: XmlPullParser): ParsedAppFilter {
        val mapping = LinkedHashMap<String, String>()
        val packageIndex = LinkedHashMap<String, String>()
        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG && parser.name == "item") {
                val component = parser.getAttributeValue(null, "component")
                val drawable = parser.getAttributeValue(null, "drawable")?.trim()
                val parsed = parseComponentAttr(component)
                if (parsed != null && !drawable.isNullOrEmpty()) {
                    mapping["${parsed.first}/${parsed.second}"] = drawable
                    packageIndex.putIfAbsent(parsed.first, drawable)
                }
            }
            eventType = parser.next()
        }
        return ParsedAppFilter(
            componentMapping = mapping,
            packagePrefixIndex = packageIndex,
        )
    }

    fun parseAppFilter(parser: XmlPullParser): Map<String, String> =
        parseAppFilterWithIndex(parser).componentMapping

    fun buildPackagePrefixIndex(componentMapping: Map<String, String>): Map<String, String> {
        val packageIndex = LinkedHashMap<String, String>()
        for ((componentKey, drawable) in componentMapping) {
            val slash = componentKey.indexOf('/')
            if (slash > 0 && drawable.isNotBlank()) {
                val pkg = componentKey.substring(0, slash)
                packageIndex.putIfAbsent(pkg, drawable.trim())
            }
        }
        return packageIndex
    }

    fun resolveDrawableCandidates(
        parsed: ParsedAppFilter,
        key: ComponentKey,
        aliasPackages: List<String> = emptyList(),
    ): List<String> {
        val candidates = LinkedHashSet<String>()
        parsed.componentMapping["${key.packageName}/${key.activityClass}"]?.let { candidates.add(it) }
        parsed.packagePrefixIndex[key.packageName]?.let { candidates.add(it) }
        for (aliasPkg in aliasPackages) {
            if (aliasPkg.isNotBlank()) {
                parsed.packagePrefixIndex[aliasPkg]?.let { candidates.add(it) }
            }
        }
        return candidates.toList()
    }

    fun resolveDrawableName(
        parsed: ParsedAppFilter,
        key: ComponentKey,
        aliasPackages: List<String> = emptyList(),
    ): String? = resolveDrawableCandidates(parsed, key, aliasPackages).firstOrNull()

    fun parseDrawableCatalog(parser: XmlPullParser): List<String> {
        val drawables = LinkedHashSet<String>()
        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG && parser.name == "item") {
                val drawable = parser.getAttributeValue(null, "drawable")?.trim()
                if (!drawable.isNullOrEmpty()) {
                    drawables.add(drawable)
                }
            }
            eventType = parser.next()
        }
        return drawables.toList()
    }
}

open class IconPackGateway(
    private val context: Context? = null,
    private val dispatchers: AuroraDispatchers? = null,
) {
    private val parsedPacks = ConcurrentHashMap<String, ParsedAppFilter>()
    private val parsedDrawableCatalogs = ConcurrentHashMap<String, List<String>>()
    private val packResourcesCache = ConcurrentHashMap<String, Resources>()
    private val packMappingLocks = ConcurrentHashMap<String, Mutex>()
    private val packCatalogLocks = ConcurrentHashMap<String, Mutex>()

    open suspend fun discoverIconPacks(): List<IconPackCandidate> =
        withContext(dispatchers?.io ?: kotlinx.coroutines.Dispatchers.IO) {
            val ctx = context ?: return@withContext emptyList()
            val pm = ctx.packageManager
            val actions = listOf(
                "org.adw.launcher.THEMES",
                "com.novalauncher.THEME",
                "com.gau.go.launcherex.theme",
            )
            val discovered = LinkedHashMap<String, IconPackCandidate>()
            for (action in actions) {
                val resolved = safeSystemCall {
                    pm.queryIntentActivities(Intent(action), PackageManager.GET_META_DATA)
                }.getOrNull().orEmpty()
                for (info in resolved) {
                    val pkg = info.activityInfo?.packageName ?: continue
                    if (pkg == ctx.packageName || discovered.containsKey(pkg)) continue
                    val label = safeSystemCall { info.loadLabel(pm).toString() }.getOrNull() ?: pkg
                    discovered[pkg] = IconPackCandidate(packageName = pkg, label = label)
                }
            }
            discovered.values.sortedBy { it.label.lowercase() }
        }

    open suspend fun listDrawablesInPack(
        packPackage: String,
        limit: Int = 120,
    ): List<String> = withContext(dispatchers?.io ?: kotlinx.coroutines.Dispatchers.IO) {
        if (packPackage.isBlank() || limit <= 0 || context == null) return@withContext emptyList()
        val catalog = getOrLoadDrawableCatalog(packPackage)
        val parsed = getOrLoadPackMapping(packPackage)
        val combined = LinkedHashSet<String>()
        catalog.forEach { if (it.isNotBlank()) combined.add(it) }
        parsed.componentMapping.values.forEach { if (it.isNotBlank()) combined.add(it) }
        combined
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
            .take(limit)
    }

    open fun loadSpecificDrawable(
        packPackage: String,
        drawableName: String,
    ): Drawable? {
        if (packPackage.isBlank() || drawableName.isBlank()) return null
        val ctx = context ?: return null
        return safeSystemCall {
            val packRes: Resources = getPackResources(packPackage) ?: return@safeSystemCall null
            val resId = packRes.getIdentifier(drawableName, "drawable", packPackage)
                .takeIf { it != 0 }
                ?: packRes.getIdentifier(drawableName, "mipmap", packPackage)
            if (resId == 0) {
                null
            } else {
                val requestDpi = maxOf(ctx.resources.displayMetrics.densityDpi, DisplayMetrics.DENSITY_XXHIGH)
                ResourcesCompat.getDrawableForDensity(packRes, resId, requestDpi, null)
                    ?: ResourcesCompat.getDrawable(packRes, resId, null)
            }
        }.getOrNull()
    }

    open suspend fun loadCustomDrawable(
        packPackage: String,
        key: ComponentKey,
        aliasPackages: List<String> = emptyList(),
    ): Drawable? = withContext(dispatchers?.io ?: kotlinx.coroutines.Dispatchers.IO) {
        if (packPackage.isBlank() || context == null) return@withContext null
        val parsed = getOrLoadPackMapping(packPackage)
        val candidates = IconPackXmlParser.resolveDrawableCandidates(parsed, key, aliasPackages)
        for (drawableName in candidates) {
            loadSpecificDrawable(packPackage, drawableName)?.let { return@withContext it }
        }
        null
    }

    fun clearCache() {
        parsedPacks.clear()
        parsedDrawableCatalogs.clear()
        packResourcesCache.clear()
    }

    fun evictPack(packPackage: String): Boolean {
        if (packPackage.isBlank()) return false
        val removedPack = parsedPacks.remove(packPackage) != null
        val removedCatalog = parsedDrawableCatalogs.remove(packPackage) != null
        val removedRes = packResourcesCache.remove(packPackage) != null
        return removedPack || removedCatalog || removedRes
    }

    fun isPackCached(packPackage: String): Boolean {
        if (packPackage.isBlank()) return false
        return parsedPacks.containsKey(packPackage) ||
            parsedDrawableCatalogs.containsKey(packPackage) ||
            packResourcesCache.containsKey(packPackage)
    }

    private fun getPackResources(packPackage: String): Resources? {
        packResourcesCache[packPackage]?.let { return it }
        val ctx = context ?: return null
        val loaded = safeSystemCall {
            ctx.packageManager.getResourcesForApplication(packPackage)
        }.getOrNull() ?: return null
        return packResourcesCache.putIfAbsent(packPackage, loaded) ?: loaded
    }

    private suspend fun getOrLoadPackMapping(packPackage: String): ParsedAppFilter {
        parsedPacks[packPackage]?.let { return it }
        val lock = packMappingLocks.computeIfAbsent(packPackage) { Mutex() }
        return lock.withLock {
            parsedPacks[packPackage] ?: loadPackMapping(packPackage).also {
                parsedPacks[packPackage] = it
            }
        }
    }

    private suspend fun getOrLoadDrawableCatalog(packPackage: String): List<String> {
        parsedDrawableCatalogs[packPackage]?.let { return it }
        val lock = packCatalogLocks.computeIfAbsent(packPackage) { Mutex() }
        return lock.withLock {
            parsedDrawableCatalogs[packPackage] ?: loadDrawableCatalog(packPackage).also {
                parsedDrawableCatalogs[packPackage] = it
            }
        }
    }

    private fun loadPackMapping(packPackage: String): ParsedAppFilter {
        val empty = ParsedAppFilter(emptyMap(), emptyMap())
        if (context == null) return empty
        return safeSystemCall {
            val packRes = getPackResources(packPackage) ?: return@safeSystemCall empty
            val xmlId = packRes.getIdentifier("appfilter", "xml", packPackage)
            if (xmlId != 0) {
                packRes.getXml(xmlId).use { parser ->
                    return@safeSystemCall IconPackXmlParser.parseAppFilterWithIndex(parser)
                }
            }
            packRes.assets.open("appfilter.xml").use { stream ->
                val factory = XmlPullParserFactory.newInstance().apply {
                    isNamespaceAware = false
                }
                val parser = factory.newPullParser()
                parser.setInput(stream, Charsets.UTF_8.name())
                IconPackXmlParser.parseAppFilterWithIndex(parser)
            }
        }.getOrNull() ?: empty
    }

    private fun loadDrawableCatalog(packPackage: String): List<String> {
        if (context == null) return emptyList()
        return safeSystemCall {
            val packRes = getPackResources(packPackage) ?: return@safeSystemCall emptyList()
            val xmlId = packRes.getIdentifier("drawable", "xml", packPackage)
            if (xmlId != 0) {
                packRes.getXml(xmlId).use { parser ->
                    return@safeSystemCall IconPackXmlParser.parseDrawableCatalog(parser)
                }
            }
            packRes.assets.open("drawable.xml").use { stream ->
                val factory = XmlPullParserFactory.newInstance().apply {
                    isNamespaceAware = false
                }
                val parser = factory.newPullParser()
                parser.setInput(stream, Charsets.UTF_8.name())
                IconPackXmlParser.parseDrawableCatalog(parser)
            }
        }.getOrNull().orEmpty()
    }
}
