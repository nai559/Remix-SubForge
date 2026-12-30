package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.RebassConfig
import com.example.model.RebassMode
import com.example.model.RebassPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.subForgeDataStore by preferencesDataStore(name = "subforge_prefs")

/**
 * Persists active DSP session settings and user-created custom presets locally in DataStore.
 */
class PresetRepository(private val context: Context) {

    private val keyActiveConfig = stringPreferencesKey("active_rebass_config_v1")
    private val keyCustomPresets = stringPreferencesKey("custom_rebass_presets_v1")

    val savedActiveConfig: Flow<RebassConfig?> = context.subForgeDataStore.data.map { prefs ->
        prefs[keyActiveConfig]?.let { decodeConfig(it) }
    }

    val customPresets: Flow<List<RebassPreset>> = context.subForgeDataStore.data.map { prefs ->
        val raw = prefs[keyCustomPresets] ?: return@map emptyList()
        decodePresets(raw)
    }

    suspend fun saveActiveConfig(config: RebassConfig) {
        context.subForgeDataStore.edit { prefs ->
            prefs[keyActiveConfig] = encodeConfig(config).toString()
        }
    }

    suspend fun saveCustomPreset(preset: RebassPreset, existing: List<RebassPreset>) {
        val updated = listOf(preset) + existing.filterNot { it.id == preset.id }
        context.subForgeDataStore.edit { prefs ->
            prefs[keyCustomPresets] = encodePresets(updated)
        }
    }

    suspend fun deleteCustomPreset(presetId: String, existing: List<RebassPreset>) {
        val updated = existing.filterNot { it.id == presetId }
        context.subForgeDataStore.edit { prefs ->
            prefs[keyCustomPresets] = encodePresets(updated)
        }
    }

    private fun encodeConfig(c: RebassConfig): JSONObject = JSONObject().apply {
        put("mode", c.mode.name)
        put("fixedFrequencyHz", c.fixedFrequencyHz.toDouble())
        put("lowCutoffHz", c.lowCutoffHz.toDouble())
        put("highCutoffHz", c.highCutoffHz.toDouble())
        put("bassBoostDb", c.bassBoostDb.toDouble())
        put("subHarmonicMix", c.subHarmonicMix.toDouble())
        put("playbackSpeed", c.playbackSpeed.toDouble())
        put("vocalPreserveEnabled", c.vocalPreserveEnabled)
        put("vocalPreserveStrength", c.vocalPreserveStrength.toDouble())
        put("limiterEnabled", c.limiterEnabled)
        put("bypassed", c.bypassed)
        put("preampDb", c.preampDb.toDouble())
        put("eqGainsDb", JSONArray(c.eqGainsDb.map { it.toDouble() }))
    }

    private fun decodeConfig(jsonStr: String): RebassConfig? = runCatching {
        val obj = JSONObject(jsonStr)
        val eqArr = obj.optJSONArray("eqGainsDb")
        val eqList = List(7) { i ->
            if (eqArr != null && i < eqArr.length()) eqArr.optDouble(i, 0.0).toFloat() else 0f
        }
        val mode = runCatching { RebassMode.valueOf(obj.optString("mode")) }
            .getOrDefault(RebassMode.AUTO_REBASS)
        RebassConfig(
            mode = mode,
            fixedFrequencyHz = obj.optDouble("fixedFrequencyHz", 32.0).toFloat(),
            lowCutoffHz = obj.optDouble("lowCutoffHz", 30.0).toFloat(),
            highCutoffHz = obj.optDouble("highCutoffHz", 35.0).toFloat(),
            bassBoostDb = obj.optDouble("bassBoostDb", 9.0).toFloat(),
            subHarmonicMix = obj.optDouble("subHarmonicMix", 0.55).toFloat(),
            playbackSpeed = obj.optDouble("playbackSpeed", 1.0).toFloat(),
            vocalPreserveEnabled = obj.optBoolean("vocalPreserveEnabled", true),
            vocalPreserveStrength = obj.optDouble("vocalPreserveStrength", 0.78).toFloat(),
            limiterEnabled = obj.optBoolean("limiterEnabled", true),
            bypassed = obj.optBoolean("bypassed", false),
            preampDb = obj.optDouble("preampDb", 0.0).toFloat(),
            eqGainsDb = eqList
        )
    }.getOrNull()

    private fun encodePresets(list: List<RebassPreset>): String {
        val arr = JSONArray()
        for (p in list) {
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("subtitle", p.subtitle)
                put("tag", p.tag)
                put("config", encodeConfig(p.config))
            })
        }
        return arr.toString()
    }

    private fun decodePresets(raw: String): List<RebassPreset> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val cfg = decodeConfig(obj.getJSONObject("config").toString()) ?: continue
                add(
                    RebassPreset(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        subtitle = obj.optString("subtitle", "Custom Rebass Preset"),
                        tag = obj.optString("tag", "CUSTOM"),
                        isFactory = false,
                        config = cfg
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}
