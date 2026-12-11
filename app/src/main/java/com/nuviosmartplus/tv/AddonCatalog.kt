package com.nuviosmartplus.tv

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.UUID

internal data class CatalogRow(val key: String, val label: String, val titles: List<AddonTitle>)
internal data class AddonTitle(
    val id: String,
    val type: String,
    val name: String,
    val poster: String?,
    val description: String?,
)

internal data class AddonEpisode(val id: String, val name: String)
internal data class TitleDetails(val description: String?, val episodes: List<AddonEpisode>)
internal data class AddonResource(val name: String, val types: Set<String>, val prefixes: Set<String>)

internal class AddonManifest(
    val addon: NuvioAddon,
    private val endpoint: URI,
    private val types: Set<String>,
    private val prefixes: Set<String>,
    private val resources: List<AddonResource>,
    val catalogs: List<Pair<String, String>>,
) {
    fun supports(resource: String, type: String, id: String): Boolean =
        resources.any {
            val supportedTypes = it.types.ifEmpty { types }
            val supportedPrefixes = it.prefixes.ifEmpty { prefixes }
            it.name == resource && (supportedTypes.isEmpty() || type in supportedTypes) &&
                (supportedPrefixes.isEmpty() || supportedPrefixes.any(id::startsWith))
        }

    fun request(resource: String, type: String, id: String): JSONObject =
        JSONObject(fetchJson(addonUrl(endpoint, resource, type, id)))
}

internal data class PlaybackSubtitle(val url: String, val language: String?)
internal data class PlaybackSource(
    val id: String,
    val label: String,
    val url: String,
    val hls: Boolean = false,
    val userAgent: String? = null,
    val subtitles: List<PlaybackSubtitle> = emptyList(),
)

internal class AddonCatalog {
    private val requests = Semaphore(4)

    suspend fun load(
        addons: List<NuvioAddon>,
        onManifest: (index: Int, manifest: AddonManifest) -> Unit,
        onRow: (addonIndex: Int, rowIndex: Int, row: CatalogRow) -> Unit,
    ): CatalogResult = coroutineScope {
        val results = addons.mapIndexed { addonIndex, addon ->
            async {
                val manifest = attempt {
                    val url = manifestUrl(addon.url)
                    parseManifest(addon, url, JSONObject(fetchJson(url)))
                } ?: return@async 1
                onManifest(addonIndex, manifest)
                val failures = coroutineScope {
                    manifest.catalogs.mapIndexed { rowIndex, (type, id) ->
                        async {
                            val row = attempt {
                                val titles = manifest.request("catalog", type, id).array("metas").objects()
                                    .mapNotNull { parseTitle(it, type) }
                                    .distinctBy { it.type to it.id }
                                CatalogRow("${addon.id}:$rowIndex", "${addon.name} · $id", titles)
                            }
                            if (row != null && row.titles.isNotEmpty()) onRow(addonIndex, rowIndex, row)
                            if (row == null) 1 else 0
                        }
                    }.awaitAll().sum()
                }
                failures
            }
        }.awaitAll()
        CatalogResult(results.sum())
    }

    suspend fun details(addons: List<AddonManifest>, title: AddonTitle): TitleDetails = coroutineScope {
        val responses = addons.filter { it.supports("meta", title.type, title.id) }.map { manifest ->
            async { attempt { manifest.request("meta", title.type, title.id).optJSONObject("meta") } }
        }.awaitAll().filterNotNull()
        val episodes = responses.firstNotNullOfOrNull { response ->
            response.array("videos").objects().mapNotNull { video ->
                val id = video.nonEmpty("id") ?: return@mapNotNull null
                val number = video.optInt("episode")
                val season = video.optInt("season")
                val name = video.nonEmpty("title") ?: video.nonEmpty("name") ?: "Episódio $number"
                AddonEpisode(id, if (season > 0 && number > 0) "T$season · E$number · $name" else name)
            }.distinctBy(AddonEpisode::id).takeIf { it.isNotEmpty() }
        }.orEmpty()
        TitleDetails(responses.firstNotNullOfOrNull { it.nonEmpty("description") } ?: title.description, episodes)
    }

    suspend fun sources(addons: List<AddonManifest>, type: String, id: String): SourceResult = coroutineScope {
        val streams = async {
            addons.filter { it.supports("stream", type, id) }.map { manifest ->
                async {
                    attempt { parseStreams(manifest.addon, manifest.request("stream", type, id)) }
                }
            }.awaitAll()
        }
        val subtitles = async {
            addons.filter { it.supports("subtitles", type, id) }.map { manifest ->
                async { attempt { parseSubtitles(manifest.request("subtitles", type, id)) }.orEmpty() }
            }.awaitAll().flatten().distinctBy(PlaybackSubtitle::url)
        }
        val results = streams.await()
        val tracks = subtitles.await()
        SourceResult(
            sources = results.filterNotNull().flatten().map { it.copy(subtitles = it.subtitles + tracks) },
            failedAddons = results.count { it == null },
        )
    }

    private suspend fun <T> attempt(load: () -> T): T? = requests.withPermit {
        try {
            withContext(Dispatchers.IO) { load() }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
    }
}

internal data class CatalogResult(val failedRequests: Int)
internal data class SourceResult(val sources: List<PlaybackSource>, val failedAddons: Int)

internal fun manifestUrl(value: String): URI {
    val url = requireNotNull(httpsUri(value.trim().replaceFirst(Regex("^stremio://", RegexOption.IGNORE_CASE), "https://")))
    val path = url.rawPath.trimEnd('/')
    val manifestPath = if (path.endsWith("/manifest.json")) path else "$path/manifest.json"
    return rawUri(url, manifestPath)
}

internal fun addonUrl(manifest: URI, resource: String, type: String, id: String): URI {
    val base = manifest.rawPath.removeSuffix("/manifest.json")
    val path = listOf(resource, type, id).joinToString("/") { segment ->
        URLEncoder.encode(segment, "UTF-8").replace("+", "%20").replace("%3A", ":")
    }
    return rawUri(manifest, "$base/$path.json")
}

private fun rawUri(url: URI, path: String): URI =
    URI.create("https://${url.rawAuthority}$path" + url.rawQuery?.let { "?$it" }.orEmpty())

internal fun httpsUri(value: String?): URI? {
    return value?.trim()?.let {
        try {
            URI.create(it).takeIf { url ->
                url.scheme.equals("https", ignoreCase = true) && url.host != null &&
                    url.rawUserInfo == null && url.rawFragment == null
            }
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

internal fun parseManifest(addon: NuvioAddon, endpoint: URI, json: JSONObject): AddonManifest {
    val resources = json.array("resources").let { entries ->
        (0 until entries.length()).mapNotNull { index ->
            when (val item = entries.opt(index)) {
                is String -> AddonResource(item, emptySet(), emptySet())
                is JSONObject -> item.nonEmpty("name")?.let {
                    AddonResource(it, item.strings("types"), item.strings("idPrefixes"))
                }
                else -> null
            }
        }
    }
    val catalogs = json.array("catalogs").objects().mapNotNull { catalog ->
        val type = catalog.nonEmpty("type") ?: return@mapNotNull null
        val id = catalog.nonEmpty("id") ?: return@mapNotNull null
        if (catalog.array("extra").objects().any { it.optBoolean("isRequired") } ||
            catalog.array("extraRequired").length() > 0
        ) return@mapNotNull null
        type to id
    }.distinct()
    return AddonManifest(addon, endpoint, json.strings("types"), json.strings("idPrefixes"), resources, catalogs)
}

private fun parseTitle(item: JSONObject, type: String): AddonTitle? {
    return AddonTitle(
        id = item.nonEmpty("id") ?: return null,
        type = item.nonEmpty("type") ?: type,
        name = item.nonEmpty("name") ?: return null,
        poster = httpsUri(item.nonEmpty("poster"))?.toString(),
        description = item.nonEmpty("description"),
    )
}

internal fun parseStreams(addon: NuvioAddon, json: JSONObject): List<PlaybackSource> =
    json.array("streams").objects().mapIndexedNotNull { index, item ->
        val url = httpsUri(item.nonEmpty("url")) ?: return@mapIndexedNotNull null
        val description = item.nonEmpty("name") ?: item.nonEmpty("title") ?: "Fonte ${index + 1}"
        val proxyHeaders = item.optJSONObject("behaviorHints")?.optJSONObject("proxyHeaders")
        val requestHeaders = proxyHeaders?.optJSONObject("request")
        val keys = requestHeaders?.keys()?.asSequence()?.toList().orEmpty()
        if (keys.size > 1 || keys.any { !it.equals("User-Agent", ignoreCase = true) } ||
            (proxyHeaders?.optJSONObject("response")?.length() ?: 0) > 0
        ) return@mapIndexedNotNull null
        val userAgent = keys.singleOrNull()?.let { key ->
            requestHeaders?.nonEmpty(key)?.takeIf { value ->
                value.length <= 256 && value.all { it in ' '..'~' }
            } ?: return@mapIndexedNotNull null
        }
        val mimeType = item.nonEmpty("mimeType")?.substringBefore(';')?.trim()?.lowercase()
        val isHls = mimeType == "application/vnd.apple.mpegurl" || mimeType == "application/x-mpegurl" ||
            url.path.endsWith(".m3u8", ignoreCase = true)
        val sourceKey = UUID.nameUUIDFromBytes("$url\n$userAgent".toByteArray(Charsets.UTF_8))
        PlaybackSource(
            id = "${addon.id}:$sourceKey",
            label = "${addon.name} · ${description.lineSequence().first().take(100)}",
            url = url.toString(),
            hls = isHls,
            userAgent = userAgent,
            subtitles = parseSubtitles(item),
        )
    }.distinctBy(PlaybackSource::id)

private fun parseSubtitles(item: JSONObject): List<PlaybackSubtitle> =
    item.array("subtitles").objects().mapNotNull {
        val uri = httpsUri(it.nonEmpty("url")) ?: return@mapNotNull null
        if (uri.path.substringAfterLast('.').lowercase() !in setOf("vtt", "srt")) return@mapNotNull null
        PlaybackSubtitle(uri.toString(), it.nonEmpty("lang"))
    }

private fun JSONObject.array(key: String): JSONArray = optJSONArray(key) ?: JSONArray()

private fun JSONObject.strings(key: String): Set<String> = array(key).let { entries ->
    (0 until entries.length()).mapNotNull { entries.opt(it) as? String }.toSet()
}
