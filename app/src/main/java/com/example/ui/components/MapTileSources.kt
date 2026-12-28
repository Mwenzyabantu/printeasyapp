package com.example.ui.components

import android.net.Uri
import com.example.BuildConfig
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.MapTileIndex

/**
 * Centralized map tile sources for both Customer and Shop Owner maps.
 * Reads CARTO_API_KEY from BuildConfig (injected via AI Studio Secrets panel / .env).
 * Falls back cleanly to Esri World Street Map when no key is configured so users
 * never see an "API KEY REQUIRED" watermark.
 */
object MapTileSources {
    private const val PLACEHOLDER_KEY = "YOUR_CARTO_API_KEY"

    val configuredCartoApiKey: String?
        get() = BuildConfig.CARTO_API_KEY
            .trim()
            .takeIf { it.isNotEmpty() && !it.equals(PLACEHOLDER_KEY, ignoreCase = true) }

    val isCartoConfigured: Boolean
        get() = configuredCartoApiKey != null

    val streetTileSource: OnlineTileSourceBase
        get() = configuredCartoApiKey?.let { buildCartoVoyager(it) } ?: EsriStreetTileSource

    val esriSatelliteTileSource: OnlineTileSourceBase = object : OnlineTileSourceBase(
        "EsriWorldImagery",
        0,
        18,
        256,
        "",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"),
        "© Esri, Maxar, Earthstar Geographics",
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            return "$baseUrl$z/$y/$x"
        }
    }

    val esriTerrainTileSource: OnlineTileSourceBase = object : OnlineTileSourceBase(
        "EsriWorldTopo",
        0,
        18,
        256,
        "",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/"),
        "© Esri, USGS, NOAA, OpenStreetMap contributors",
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            return "$baseUrl$z/$y/$x"
        }
    }

    val EsriStreetTileSource: OnlineTileSourceBase = object : OnlineTileSourceBase(
        "EsriWorldStreet",
        0,
        18,
        256,
        "",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/"),
        "© Esri, HERE, Garmin, OpenStreetMap contributors",
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            return "$baseUrl$z/$y/$x"
        }
    }

    private fun buildCartoVoyager(apiKey: String): OnlineTileSourceBase {
        val encodedKey = Uri.encode(apiKey)
        return object : OnlineTileSourceBase(
            // Distinct cache name avoids serving previously cached watermarked tiles.
            "CartoVoyagerKeyed",
            0,
            20,
            256,
            ".png",
            arrayOf(
                "https://a.basemaps.cartocdn.com/rastertiles/voyager/",
                "https://b.basemaps.cartocdn.com/rastertiles/voyager/",
                "https://c.basemaps.cartocdn.com/rastertiles/voyager/",
                "https://d.basemaps.cartocdn.com/rastertiles/voyager/",
            ),
            "© OpenStreetMap contributors © CARTO",
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                val z = MapTileIndex.getZoom(pMapTileIndex)
                val x = MapTileIndex.getX(pMapTileIndex)
                val y = MapTileIndex.getY(pMapTileIndex)
                return "$baseUrl$z/$x/$y$mImageFilenameEnding?key=$encodedKey"
            }
        }
    }
}
