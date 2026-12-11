package com.nuviosmartplus.tv

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonContractTest {
    private val addon = NuvioAddon("addon-1", "Teste", "https://addon.example/config")

    @Test
    fun configuredManifestKeepsEncodedPathAndQuery() {
        val manifest = manifestUrl("stremio://addon.example/test%2Fconfig/manifest.json?key=a%2Bb")
        assertEquals(
            "https://addon.example/test%2Fconfig/stream/series/tt1:2:3.json?key=a%2Bb",
            addonUrl(manifest, "stream", "series", "tt1:2:3").toString(),
        )
        assertEquals("/config/manifest.json", manifestUrl(addon.url).path)
    }

    @Test
    fun capabilityOverridesAndRequiredCatalogFilters() {
        val manifest = parseManifest(addon, manifestUrl(addon.url), JSONObject("""
            {
              "types": ["movie"],
              "idPrefixes": ["tt"],
              "resources": [
                "meta",
                {"name":"stream", "types":["series"], "idPrefixes":["tmdb:"]}
              ],
              "catalogs": [
                {"type":"movie","id":"recent"},
                {"type":"series","id":"lookup","extra":[{"name":"search","isRequired":true}]}
              ]
            }
        """.trimIndent()))
        assertTrue(manifest.supports("meta", "movie", "tt42"))
        assertTrue(manifest.supports("stream", "series", "tmdb:42:1:2"))
        assertFalse(manifest.supports("stream", "movie", "tt42"))
        assertFalse(manifest.supports("stream", "series", "tt42"))
        assertEquals(listOf("movie" to "recent"), manifest.catalogs)
    }

    @Test
    fun acceptsPlayableHttpsAndDropsExternalOrUnsupportedSources() {
        val sources = parseStreams(addon, JSONObject("""
            {"streams":[
              {"url":"https://video.example/show.M3U8?key=1",
               "subtitles":[{"url":"https://video.example/pt.vtt","lang":"pt"}]},
              {"externalUrl":"https://video.example/app"},
              {"infoHash":"torrent-hash"},
              {"url":"file:///sdcard/video.mp4"},
              {"url":"http://video.example/cleartext.mp4"},
              {"url":"https://video.example/movie.mp4"}
            ]}
        """.trimIndent()))
        assertEquals(2, sources.size)
        assertTrue(sources.first().hls)
        assertEquals("pt", sources.first().subtitles.single().language)
        assertFalse(sources.last().hls)
    }

    @Test
    fun identifiesOpaqueHlsAndFiltersUnsupportedProxyHeaders() {
        val sources = parseStreams(addon, JSONObject("""
            {"streams":[
              {"url":"https://video.example/playlist?id=42","mimeType":"application/x-mpegURL; charset=utf-8",
               "behaviorHints":{"proxyHeaders":{"request":{"USER-AGENT":"Nuvio Test"}}}},
              {"url":"https://video.example/file.mp4",
               "behaviorHints":{"proxyHeaders":{"request":{"Referer":"https://addon.example"}}}},
              {"url":"https://video.example/other.mp4",
               "behaviorHints":{"proxyHeaders":{"request":{"Cookie":"ignored","User-Agent":"ignored"}}}},
              {"url":"https://video.example/third.mp4",
               "behaviorHints":{"proxyHeaders":{"response":{"Content-Type":"video/mp4"}}}}
            ]}
        """.trimIndent()))
        assertTrue(sources.single().hls)
        assertEquals("Nuvio Test", sources.single().userAgent)
    }

    @Test
    fun sourceIdentitySurvivesOrderingAndRemovesDuplicates() {
        fun ids(vararg paths: String): Map<String, String> {
            val streams = JSONArray()
            paths.forEach { path -> streams.put(JSONObject().put("url", "https://video.example/$path")) }
            return parseStreams(addon, JSONObject().put("streams", streams)).associate { it.url to it.id }
        }
        val urls = JSONObject("""{"streams":[{"url":"https://video.example/a.mp4"},{"url":"https://video.example/a.mp4"}]}""")
        assertEquals(1, parseStreams(addon, urls).size)
        assertEquals(ids("a.mp4", "b.m3u8"), ids("b.m3u8", "a.mp4"))
    }

    @Test
    fun profileParsingPreservesProtectedAndSharedProfiles() {
        val profiles = parseProfiles(JSONArray("""
            [
              {"profile_index":2,"name":"Secundário","uses_primary_addons":true,"pin_enabled":true},
              {"profile_index":1,"name":"Principal","uses_primary_addons":false,"pin_enabled":false}
            ]
        """.trimIndent()))
        assertEquals(listOf(1, 2), profiles.map(NuvioProfile::index))
        assertTrue(profiles.last().usesPrimaryAddons)
        assertTrue(profiles.last().pinEnabled)
    }
}
