package com.example.data.repository.shared

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class RegionItem(
    val id: String,
    val name: String,
    val postalCode: String = ""
)

/**
 * Fetches Indonesian administrative region data (Kemendagri) from the static
 * emsifa v2 CDN API (`https://www.emsifa.com/api-wilayah-indonesia/v2`).
 * No API key is required; responses are cached in-memory for the app session.
 */
object IndonesiaRegionRepository {

    private const val BASE_URL = "https://www.emsifa.com/api-wilayah-indonesia/v2"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var cachedProvinces: List<RegionItem>? = null
    private val regenciesCache = ConcurrentHashMap<String, List<RegionItem>>()
    private val districtsCache = ConcurrentHashMap<String, List<RegionItem>>()
    private val villagesCache = ConcurrentHashMap<String, List<RegionItem>>()

    suspend fun getProvinces(forceRefresh: Boolean = false): Result<List<RegionItem>> {
        if (!forceRefresh) {
            cachedProvinces?.let { return Result.success(it) }
        }
        return fetchList("$BASE_URL/provinces.json").onSuccess { items ->
            cachedProvinces = items
        }
    }

    suspend fun getRegencies(provinceId: String, forceRefresh: Boolean = false): Result<List<RegionItem>> {
        val cleanId = sanitizeRegionId(provinceId)
            ?: return Result.failure(IllegalArgumentException("ID provinsi tidak valid."))
        if (!forceRefresh) {
            regenciesCache[cleanId]?.let { return Result.success(it) }
        }
        return fetchList("$BASE_URL/regencies/$cleanId.json").onSuccess { items ->
            regenciesCache[cleanId] = items
        }
    }

    suspend fun getDistricts(regencyId: String, forceRefresh: Boolean = false): Result<List<RegionItem>> {
        val cleanId = sanitizeRegionId(regencyId)
            ?: return Result.failure(IllegalArgumentException("ID kabupaten/kota tidak valid."))
        if (!forceRefresh) {
            districtsCache[cleanId]?.let { return Result.success(it) }
        }
        return fetchList("$BASE_URL/districts/$cleanId.json").onSuccess { items ->
            districtsCache[cleanId] = items
        }
    }

    suspend fun getVillages(districtId: String, forceRefresh: Boolean = false): Result<List<RegionItem>> {
        val cleanId = sanitizeRegionId(districtId)
            ?: return Result.failure(IllegalArgumentException("ID kecamatan tidak valid."))
        if (!forceRefresh) {
            villagesCache[cleanId]?.let { return Result.success(it) }
        }
        return fetchList("$BASE_URL/villages/$cleanId.json").onSuccess { items ->
            villagesCache[cleanId] = items
        }
    }

    private fun sanitizeRegionId(raw: String): String? {
        val trimmed = raw.trim()
        return trimmed.takeIf { it.matches(Regex("^[0-9.]{1,20}$")) }
    }

    private suspend fun fetchList(url: String): Result<List<RegionItem>> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("Gagal memuat data wilayah (HTTP ${response.code}).")
                    )
                }
                val body = response.body?.string().orEmpty().trim()
                if (body.isBlank()) {
                    return@withContext Result.failure(IOException("Respons data wilayah kosong."))
                }
                Result.success(parseRegionArray(body))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseRegionArray(jsonBody: String): List<RegionItem> {
        val array: JSONArray = if (jsonBody.startsWith("[")) {
            JSONArray(jsonBody)
        } else {
            val root = JSONObject(jsonBody)
            root.optJSONArray("data") ?: JSONArray()
        }
        val items = ArrayList<RegionItem>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            val name = obj.optString("name", "").trim()
            if (id.isEmpty() || name.isEmpty()) continue
            val rawPostal = obj.optString("postal_code", "")
                .takeIf { it.isNotBlank() && it != "null" }
                .orEmpty()
                .filter { it.isDigit() }
                .take(5)
            items.add(RegionItem(id = id, name = name, postalCode = rawPostal))
        }
        return items
    }
}
