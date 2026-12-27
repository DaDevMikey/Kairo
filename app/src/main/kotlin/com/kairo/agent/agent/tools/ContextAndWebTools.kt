package com.kairo.agent.agent.tools

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.FloorsClimbedRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.kairo.agent.agent.AgentActionResult
import com.kairo.agent.agent.LocalPythonScriptRunner
import com.kairo.agent.agent.McpClientManager
import com.kairo.agent.data.AgentSettingsStore
import com.kairo.agent.data.EphemeralMemoryStore
import com.kairo.agent.data.MemoryStore
import com.kairo.agent.data.formatUserMemoryData
import com.kairo.agent.data.validateUserMemoryFact
import com.kairo.agent.service.NotificationCatchUpStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/**
 * Handles location, Health Connect, notifications, weather, web search, external app queries,
 * local Python calculations, memory lookups, and MCP tool execution.
 */
internal class ContextAndWebTools(
    private val context: Context,
    private val memoryStore: MemoryStore
) {

    fun getNotifications(): AgentActionResult {
        if (!NotificationCatchUpStore.isAccessGranted(context)) {
            val msg = "Notification Catch-Up access is not enabled yet. Open Settings → Connections to enable Notification Access."
            return AgentActionResult(executed = true, summary = "Notification access needed", resultData = msg, success = false)
        }
        return AgentActionResult(executed = true, summary = "Read recent notifications", resultData = NotificationCatchUpStore.formatSummary(), success = true)
    }

    @Suppress("DEPRECATION")
    fun getCurrentLocation(): AgentActionResult {
        val fineGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fineGranted && !coarseGranted) {
            return AgentActionResult(
                executed = true,
                summary = "Location permission required",
                resultData = "Location permission is not granted yet. Ask the user to allow Location in Settings → Connections.",
                success = false
            )
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return AgentActionResult(executed = true, summary = "Location service unavailable", resultData = "LocationManager unavailable", success = false)

        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        var best: Location? = null
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            if (best == null || loc.time > best.time) best = loc
        }
        if (best == null) {
            return AgentActionResult(
                executed = true,
                summary = "Location unavailable",
                resultData = "No recent location fix found. Make sure device Location/GPS is turned on.",
                success = false
            )
        }
        val addressLine = runCatching {
            val geocoder = Geocoder(context, Locale.getDefault())
            val list = geocoder.getFromLocation(best.latitude, best.longitude, 1)
            val addr = list?.firstOrNull()
            listOfNotNull(addr?.thoroughfare, addr?.locality, addr?.adminArea, addr?.countryName)
                .distinct()
                .joinToString(", ")
                .takeIf { it.isNotBlank() }
        }.getOrNull()

        val coords = "%.5f, %.5f".format(Locale.US, best.latitude, best.longitude)
        val result = if (addressLine != null) "$addressLine ($coords)" else coords
        return AgentActionResult(
            executed = true,
            summary = addressLine ?: "Located ($coords)",
            resultData = "Current device location: $result",
            success = true
        )
    }

    suspend fun getHealthSummary(): AgentActionResult {
        val sdkStatus = HealthConnectClient.getSdkStatus(context)
        if (sdkStatus != HealthConnectClient.SDK_AVAILABLE) {
            val msg = "Health Connect is not installed or unavailable on this device."
            return AgentActionResult(executed = true, summary = msg, resultData = msg, success = false)
        }
        val client = HealthConnectClient.getOrCreate(context)
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrElse { emptySet() }
        val stepsPerm = HealthPermission.getReadPermission(StepsRecord::class)
        val hrPerm = HealthPermission.getReadPermission(HeartRateRecord::class)
        val restingHrPerm = HealthPermission.getReadPermission(RestingHeartRateRecord::class)
        val sleepPerm = HealthPermission.getReadPermission(SleepSessionRecord::class)
        val distPerm = HealthPermission.getReadPermission(DistanceRecord::class)
        val calPerm = HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class)
        val activeCalPerm = HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
        val hydrationPerm = HealthPermission.getReadPermission(HydrationRecord::class)
        val floorsPerm = HealthPermission.getReadPermission(FloorsClimbedRecord::class)
        val exPerm = HealthPermission.getReadPermission(ExerciseSessionRecord::class)
        val anyGranted = listOf(stepsPerm, hrPerm, restingHrPerm, sleepPerm, distPerm, calPerm, activeCalPerm, hydrationPerm, floorsPerm, exPerm).any { it in granted }
        if (!anyGranted) {
            val msg = "Health Connect permissions are not granted yet. Open Settings → Connections to grant Health Connect access."
            return AgentActionResult(executed = true, summary = "Health Connect permission needed", resultData = msg, success = false)
        }
        val startOfDay = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()
        val last24h = Instant.now().minus(Duration.ofHours(24))
        val now = Instant.now()
        val parts = mutableListOf<String>()
        if (stepsPerm in granted) {
            runCatching {
                val agg = client.aggregate(AggregateRequest(metrics = setOf(StepsRecord.COUNT_TOTAL), timeRangeFilter = TimeRangeFilter.between(startOfDay, now)))
                parts.add("Steps today: ${agg[StepsRecord.COUNT_TOTAL] ?: 0L}")
            }
        }
        if (distPerm in granted) {
            runCatching {
                val agg = client.aggregate(AggregateRequest(metrics = setOf(DistanceRecord.DISTANCE_TOTAL), timeRangeFilter = TimeRangeFilter.between(startOfDay, now)))
                val meters = agg[DistanceRecord.DISTANCE_TOTAL]?.inMeters ?: 0.0
                if (meters > 0) parts.add("Distance today: ${"%.2f".format(Locale.US, meters / 1000.0)} km")
            }
        }
        if (calPerm in granted) {
            runCatching {
                val agg = client.aggregate(AggregateRequest(metrics = setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL), timeRangeFilter = TimeRangeFilter.between(startOfDay, now)))
                val kcal = agg[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories ?: 0.0
                if (kcal > 0) parts.add("Total calories: ${kcal.toInt()} kcal")
            }
        }
        if (activeCalPerm in granted) {
            runCatching {
                val agg = client.aggregate(AggregateRequest(metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL), timeRangeFilter = TimeRangeFilter.between(startOfDay, now)))
                val kcal = agg[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0
                if (kcal > 0) parts.add("Active calories: ${kcal.toInt()} kcal")
            }
        }
        if (hydrationPerm in granted) {
            runCatching {
                val agg = client.aggregate(AggregateRequest(metrics = setOf(HydrationRecord.VOLUME_TOTAL), timeRangeFilter = TimeRangeFilter.between(startOfDay, now)))
                val liters = agg[HydrationRecord.VOLUME_TOTAL]?.inLiters ?: 0.0
                if (liters > 0) parts.add("Hydration: ${"%.2f".format(Locale.US, liters)} L")
            }
        }
        if (floorsPerm in granted) {
            runCatching {
                val agg = client.aggregate(AggregateRequest(metrics = setOf(FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL), timeRangeFilter = TimeRangeFilter.between(startOfDay, now)))
                val floors = agg[FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL] ?: 0.0
                if (floors > 0) parts.add("Floors climbed: ${floors.toInt()}")
            }
        }
        if (restingHrPerm in granted) {
            runCatching {
                val rhrResp = client.readRecords(ReadRecordsRequest(recordType = RestingHeartRateRecord::class, timeRangeFilter = TimeRangeFilter.between(last24h, now)))
                rhrResp.records.lastOrNull()?.beatsPerMinute?.let { parts.add("Resting heart rate: $it bpm") }
            }
        }
        if (hrPerm in granted) {
            runCatching {
                val hrResp = client.readRecords(ReadRecordsRequest(recordType = HeartRateRecord::class, timeRangeFilter = TimeRangeFilter.between(startOfDay, now)))
                val allBpm = hrResp.records.flatMap { it.samples }.map { it.beatsPerMinute }
                if (allBpm.isNotEmpty()) {
                    parts.add("Heart rate: latest ${allBpm.last()} bpm (avg ${allBpm.average().toInt()} bpm)")
                }
            }
        }
        if (sleepPerm in granted) {
            runCatching {
                val sleepResp = client.readRecords(ReadRecordsRequest(recordType = SleepSessionRecord::class, timeRangeFilter = TimeRangeFilter.between(last24h, now)))
                val totalMins = sleepResp.records.sumOf { Duration.between(it.startTime, it.endTime).toMinutes() }
                if (totalMins > 0) parts.add("Sleep (24h): ${totalMins / 60}h ${totalMins % 60}m")
            }
        }
        if (exPerm in granted) {
            runCatching {
                val exResp = client.readRecords(ReadRecordsRequest(recordType = ExerciseSessionRecord::class, timeRangeFilter = TimeRangeFilter.between(startOfDay, now)))
                exResp.records.lastOrNull()?.let { session ->
                    val mins = Duration.between(session.startTime, session.endTime).toMinutes()
                    val title = session.title?.takeIf { it.isNotBlank() } ?: "Workout"
                    parts.add("Latest workout: $title ($mins min)")
                }
            }
        }
        val result = if (parts.isEmpty()) "No Health Connect records found for today yet." else parts.joinToString("; ")
        return AgentActionResult(executed = true, summary = "Read Health Connect insights", resultData = result, success = true)
    }

    suspend fun getWeather(locationQuery: String): AgentActionResult = withContext(Dispatchers.IO) {
        val clean = locationQuery.trim()
        val coords: Pair<Double, Double>? = if (clean.isEmpty() || clean.equals("current", true) || clean.equals("here", true)) {
            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (fine || coarse) {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                val best = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                    .mapNotNull { runCatching { lm?.getLastKnownLocation(it) }.getOrNull() }
                    .maxByOrNull { it.time }
                best?.let { it.latitude to it.longitude }
            } else null
        } else {
            runCatching {
                val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=${Uri.encode(clean)}&count=1&language=en&format=json"
                val geoConn = (URL(geoUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                val json = try {
                    if (geoConn.responseCode !in 200..299) return@runCatching null
                    JSONObject(geoConn.inputStream.bufferedReader().use { it.readText() })
                } finally {
                    geoConn.disconnect()
                }
                val first = json.optJSONArray("results")?.optJSONObject(0)
                if (first != null) first.getDouble("latitude") to first.getDouble("longitude") else null
            }.getOrNull()
        }

        if (coords == null) {
            return@withContext webSearch("weather $clean".trim())
        }

        return@withContext runCatching {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=${coords.first}&longitude=${coords.second}&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
            }
            val data = try {
                JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            } finally {
                conn.disconnect()
            }
            val current = data.getJSONObject("current")
            val temp = current.getDouble("temperature_2m")
            val feels = current.getDouble("apparent_temperature")
            val humidity = current.getInt("relative_humidity_2m")
            val wind = current.getDouble("wind_speed_10m")
            val code = current.getInt("weather_code")
            val condition = when (code) {
                0 -> "Clear sky"
                1, 2, 3 -> "Partly cloudy"
                45, 48 -> "Foggy"
                51, 53, 55, 61, 63, 65 -> "Rain"
                71, 73, 75 -> "Snow"
                95, 96, 99 -> "Thunderstorm"
                else -> "Variable"
            }
            val label = if (clean.isNotBlank() && !clean.equals("current", true) && !clean.equals("here", true)) clean else "Current location"
            val summary = "$label: ${temp}°C ($condition)"
            val detail = "Live weather for $label: $condition, ${temp}°C (feels like ${feels}°C), humidity $humidity%, wind $wind km/h."
            AgentActionResult(executed = true, summary = summary, resultData = detail, success = true)
        }.getOrElse {
            webSearch("weather $clean".trim())
        }
    }

    suspend fun webSearch(query: String, openBrowser: Boolean = false): AgentActionResult = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext AgentActionResult(executed = true, summary = "Empty search query", resultData = "Empty search query", success = false)

        if (openBrowser) {
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(clean)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return@withContext launchIntentOrFail(context, browserIntent, "Opened web search for \"$clean\"")
        }

        val snippets = mutableListOf<String>()

        // 1. Primary: Bing Search RSS
        runCatching {
            val bingUrl = "https://www.bing.com/search?q=${Uri.encode(clean)}&format=rss"
            val conn = (URL(bingUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
            }
            if (conn.responseCode in 200..299) {
                try {
                    val parser = android.util.Xml.newPullParser().apply {
                        setFeature(org.xmlpull.v1.XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                        setInput(conn.inputStream, "UTF-8")
                    }
                    var inItem = false
                    var currentTag = ""
                    var title = ""
                    var link = ""
                    var desc = ""
                    var eventType = parser.eventType
                    while (eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT && snippets.size < 5) {
                        when (eventType) {
                            org.xmlpull.v1.XmlPullParser.START_TAG -> {
                                currentTag = parser.name ?: ""
                                if (currentTag == "item") {
                                    inItem = true
                                    title = ""
                                    link = ""
                                    desc = ""
                                }
                            }
                            org.xmlpull.v1.XmlPullParser.TEXT -> {
                                if (inItem) {
                                    when (currentTag) {
                                        "title" -> title += parser.text
                                        "link" -> link += parser.text
                                        "description" -> desc += parser.text
                                    }
                                }
                            }
                            org.xmlpull.v1.XmlPullParser.END_TAG -> {
                                if (parser.name == "item" && inItem) {
                                    inItem = false
                                    val t = title.trim()
                                    val d = desc.replace(Regex("<[^>]*>"), "").trim()
                                    val l = link.trim()
                                    if (t.isNotEmpty() || d.isNotEmpty()) {
                                        val entry = buildString {
                                            append("• ")
                                            if (t.isNotEmpty()) append(t)
                                            if (d.isNotEmpty()) append(if (t.isNotEmpty()) " — $d" else d)
                                            if (l.isNotEmpty()) append(" ($l)")
                                        }
                                        snippets.add(entry)
                                    }
                                }
                                currentTag = ""
                            }
                        }
                        eventType = parser.next()
                    }
                } finally {
                    conn.disconnect()
                }
            } else {
                conn.disconnect()
            }
        }

        // 2. Fallback: DuckDuckGo Instant Answer API
        if (snippets.isEmpty()) {
            runCatching {
                val ddgUrl = "https://api.duckduckgo.com/?q=${Uri.encode(clean)}&format=json&no_html=1&skip_disambig=1"
                val conn = (URL(ddgUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("User-Agent", "Kairo-Android/1.5")
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        val abstractText = json.optString("AbstractText").trim()
                        val abstractUrl = json.optString("AbstractURL").trim()
                        if (abstractText.isNotEmpty()) {
                            snippets.add(if (abstractUrl.isNotEmpty()) "$abstractText (Source: $abstractUrl)" else abstractText)
                        }
                        val related = json.optJSONArray("RelatedTopics")
                        if (related != null) {
                            for (i in 0 until minOf(3, related.length())) {
                                val item = related.optJSONObject(i) ?: continue
                                val t = item.optString("Text").trim()
                                if (t.isNotEmpty()) snippets.add("• $t")
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }

        // 3. Fallback: Wikipedia Search API
        if (snippets.isEmpty()) {
            runCatching {
                val wikiSearchUrl = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=${Uri.encode(clean)}&format=json&utf8=1&srlimit=3"
                val conn = (URL(wikiSearchUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("User-Agent", "Kairo-Android/1.5")
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val wJson = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        val results = wJson.optJSONObject("query")?.optJSONArray("search")
                        if (results != null) {
                            for (i in 0 until results.length()) {
                                val item = results.optJSONObject(i) ?: continue
                                val title = item.optString("title").trim()
                                val rawSnippet = item.optString("snippet").replace(Regex("<[^>]*>"), "").trim()
                                if (title.isNotEmpty()) {
                                    val pageUrl = "https://en.wikipedia.org/wiki/${Uri.encode(title.replace(' ', '_'))}"
                                    snippets.add("• $title — $rawSnippet ($pageUrl)")
                                }
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }

        if (snippets.isNotEmpty()) {
            return@withContext AgentActionResult(
                executed = true,
                summary = "Searched web: \"$clean\"",
                resultData = "Web search results for \"$clean\":\n" + snippets.joinToString("\n"),
                success = true
            )
        }

        AgentActionResult(
            executed = true,
            summary = "No web results for \"$clean\"",
            resultData = "No web results were returned for \"$clean\". Check your internet connection or try a different query.",
            success = false
        )
    }

    fun openSpotify(query: String): AgentActionResult {
        val clean = query.trim()
        val intent = if (clean.isNotEmpty()) {
            Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:${Uri.encode(clean)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            context.packageManager.getLaunchIntentForPackage("com.spotify.music")?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            } ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://open.spotify.com")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return launchIntentOrFail(context, intent, if (clean.isNotEmpty()) "Opened Spotify for \"$clean\"" else "Opened Spotify")
    }

    fun openMapsSearch(query: String): AgentActionResult {
        val clean = query.trim()
        if (clean.isEmpty()) return AgentActionResult(executed = true, summary = "No query provided", resultData = "No query provided", success = false)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(clean)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentOrFail(context, intent, "Searched Maps for \"$clean\"")
    }

    fun searchPlayStore(query: String): AgentActionResult {
        val clean = query.trim()
        if (clean.isEmpty()) return AgentActionResult(executed = true, summary = "No query provided", resultData = "No query provided", success = false)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=${Uri.encode(clean)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentOrFail(context, intent, "Searched Play Store for \"$clean\"")
    }

    fun navigateTo(destination: String): AgentActionResult {
        val clean = destination.trim()
        if (clean.isEmpty()) return AgentActionResult(executed = true, summary = "No destination provided", resultData = "No destination provided", success = false)
        return launchIntentOrFail(context, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(clean)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "Navigating to $clean")
    }

    fun playMedia(query: String): AgentActionResult {
        val clean = query.trim()
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            putExtra(android.app.SearchManager.QUERY, clean)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentOrFail(context, intent, "Playing \"$clean\"")
    }

    fun searchYouTube(query: String): AgentActionResult {
        val clean = query.trim()
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(clean)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchIntentOrFail(context, intent, "Searched YouTube for \"$clean\"")
    }

    fun openUrl(rawUrl: String): AgentActionResult {
        val trimmed = rawUrl.trim()
        val normalized = if (
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) trimmed else "https://$trimmed"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchIntentOrFail(context, intent, "Opened $normalized")
    }

    fun translateText(text: String, targetLang: String): AgentActionResult {
        val clean = text.trim()
        if (clean.isEmpty()) return AgentActionResult(executed = true, summary = "No text to translate", resultData = "No text provided.", success = false)
        val lang = targetLang.ifBlank { "en" }
        return AgentActionResult(
            executed = true,
            summary = "Translated on-device ($lang)",
            resultData = "Translate the following text into $lang directly in your response on-device without leaving Kairo:\n$clean",
            success = true
        )
    }

    fun runPythonScript(script: String): AgentActionResult {
        // Model-provided code must stay inside the allowlisted evaluator. Native Python would
        // inherit Kairo's app-private file and network access on devices that expose python3.
        val res = LocalPythonScriptRunner.run(
            script = script,
            allowNativePython = false
        )
        val runnerTag = if (res.usedNativePython) "python3" else "local Python"
        return AgentActionResult(
            executed = true,
            summary = if (res.success) "Ran $runnerTag: ${res.output.lines().firstOrNull().orEmpty().take(48)}" else "Python error",
            resultData = res.output,
            success = res.success
        )
    }

    fun getCurrentTime(): AgentActionResult {
        val formatted = SimpleDateFormat("EEEE, MMMM d, yyyy HH:mm:ss z", Locale.getDefault()).format(Date())
        return AgentActionResult(
            executed = true,
            summary = formatted,
            resultData = "Exact current local time: $formatted",
            success = true
        )
    }

    fun calculateOrConvert(expression: String): AgentActionResult {
        val clean = expression.trim().lowercase(Locale.ROOT)
        val convRegex = Regex("""^(-?\d+(?:\.\d+)?)\s*([a-z°]+)\s*(?:to|in)\s*([a-z°]+)$""")
        convRegex.matchEntire(clean)?.let { m ->
            val v = m.groupValues[1].toDoubleOrNull()
            val from = m.groupValues[2].replace("°", "")
            val to = m.groupValues[3].replace("°", "")
            if (v != null) {
                val out = when (from to to) {
                    "c" to "f" -> v * 9.0 / 5.0 + 32.0
                    "f" to "c" -> (v - 32.0) * 5.0 / 9.0
                    "km" to "mi" -> v * 0.621371
                    "mi" to "km" -> v / 0.621371
                    "kg" to "lb", "kg" to "lbs" -> v * 2.20462
                    "lb" to "kg", "lbs" to "kg" -> v / 2.20462
                    "cm" to "in" -> v / 2.54
                    "in" to "cm" -> v * 2.54
                    else -> null
                }
                if (out != null) {
                    val formatted = "%.2f %s".format(Locale.US, out, to)
                    return AgentActionResult(executed = true, summary = "$v $from = $formatted", resultData = "$v $from = $formatted", success = true)
                }
            }
        }
        val mathRegex = Regex("""^(-?\d+(?:\.\d+)?)\s*([+\-*/%])\s*(-?\d+(?:\.\d+)?)$""")
        mathRegex.matchEntire(clean)?.let { m ->
            val a = m.groupValues[1].toDoubleOrNull()
            val op = m.groupValues[2]
            val b = m.groupValues[3].toDoubleOrNull()
            if (a != null && b != null) {
                val res = when (op) {
                    "+" -> a + b
                    "-" -> a - b
                    "*" -> a * b
                    "/" -> if (b != 0.0) a / b else null
                    "%" -> if (b != 0.0) a % b else null
                    else -> null
                }
                if (res != null) {
                    val text = if (res % 1.0 == 0.0) res.toLong().toString() else "%.4f".format(Locale.US, res).trimEnd('0').trimEnd('.')
                    return AgentActionResult(executed = true, summary = "$expression = $text", resultData = "$expression = $text", success = true)
                }
            }
        }
        return AgentActionResult(executed = true, summary = "Could not parse expression", resultData = "Could not evaluate \"$expression\".", success = false)
    }

    fun searchEphemeralMemory(query: String): AgentActionResult {
        val matches = EphemeralMemoryStore(context).search(query)
        return if (matches.isEmpty()) {
            AgentActionResult(true, "search_ephemeral_memory", "No matching local clipboard/screen memory", "No ephemeral entries matched '$query'.", false)
        } else {
            val formatted = matches.joinToString("\n") { "- [${it.source}] ${it.text}" }
            AgentActionResult(true, "search_ephemeral_memory", "Found ${matches.size} local memory match(es)", formatted, true)
        }
    }

    suspend fun readMemories(): AgentActionResult {
        val snapshot = memoryStore.loadAgentMemories()
        val result = if (snapshot.items.isEmpty() && snapshot.omittedUnsafeCount == 0) {
            "No memories are currently saved."
        } else {
            formatUserMemoryData(snapshot.items.map { it.fact }, snapshot.omittedUnsafeCount)
        }
        return AgentActionResult(executed = true, summary = "Read ${snapshot.items.size} memory item(s)", resultData = result, success = true)
    }

    suspend fun saveMemory(fact: String): AgentActionResult {
        val validatedFact = validateUserMemoryFact(fact)
            ?: return AgentActionResult(
                executed = true,
                summary = "Memory was not saved",
                resultData = "Only a single declarative user fact without instructions or tool markup can be saved.",
                success = false
            )
        val saved = memoryStore.addUserConfirmedFact(validatedFact)
        val msg = if (saved) "Remembered: $validatedFact" else "Already in memory: $validatedFact"
        return AgentActionResult(executed = true, summary = msg, resultData = msg, success = true)
    }

    suspend fun forgetMemory(query: String): AgentActionResult {
        val removed = memoryStore.deleteMatching(query)
        val msg = if (removed > 0) "Forgot $removed memory item(s)" else "No matching memory found"
        return AgentActionResult(executed = true, summary = msg, resultData = msg, success = true)
    }

    suspend fun callMcpTool(server: String, toolName: String, arguments: JSONObject): AgentActionResult {
        val servers = McpClientManager.parseServerUrls(
            AgentSettingsStore(context).load().mcpServerUrls
        )
        val targetServer = server.trim().ifBlank { servers.firstOrNull().orEmpty() }
        if (targetServer.isBlank()) {
            return AgentActionResult(executed = true, summary = "No MCP server configured", resultData = "Add an MCP server URL in Settings → AI Engine & Servers first.", success = false)
        }
        if (servers.none { it.equals(targetServer, ignoreCase = true) }) {
            return AgentActionResult(
                executed = true,
                summary = "MCP server not allowed",
                resultData = "The MCP server URL is not in your configured MCP servers list.",
                success = false
            )
        }
        val cleanTool = toolName.trim()
        if (cleanTool.isBlank()) {
            return AgentActionResult(executed = true, summary = "No MCP tool name", resultData = "Specify an MCP tool name.", success = false)
        }
        val res = McpClientManager.callTool(targetServer, cleanTool, arguments)
        return res.fold(
            onSuccess = { out -> AgentActionResult(executed = true, summary = "MCP: $cleanTool", resultData = out, success = true) },
            onFailure = { err -> AgentActionResult(executed = true, summary = "MCP error", resultData = err.localizedMessage ?: "MCP call failed", success = false) }
        )
    }
}
