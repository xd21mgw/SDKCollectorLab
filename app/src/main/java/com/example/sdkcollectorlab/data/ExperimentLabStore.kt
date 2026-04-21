package com.example.sdkcollectorlab.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

interface ExperimentLabStore {
    fun loadLatestSpec(): ExperimentSpec?
    fun saveLatestSpec(spec: ExperimentSpec)
    fun loadPresets(): List<ExperimentPreset>
    fun savePreset(spec: ExperimentSpec): List<ExperimentPreset>
    fun loadLastExportRecord(): ExportRecord?
    fun saveLastExportRecord(record: ExportRecord)
}

class SharedPreferencesExperimentLabStore(
    context: Context,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val maxPresets: Int = 5,
) : ExperimentLabStore {
    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    override fun loadLatestSpec(): ExperimentSpec? {
        return preferences.getString(KEY_LATEST_SPEC, null)?.let {
            runCatching { storeJson.decodeFromString<ExperimentSpec>(it) }.getOrNull()
        }
    }

    override fun saveLatestSpec(spec: ExperimentSpec) {
        preferences.edit().putString(
            KEY_LATEST_SPEC,
            storeJson.encodeToString(spec),
        ).apply()
    }

    override fun loadPresets(): List<ExperimentPreset> {
        return preferences.getString(KEY_PRESETS, null)?.let {
            runCatching {
                storeJson.decodeFromString(ListSerializer(ExperimentPreset.serializer()), it)
            }.getOrNull()
        }.orEmpty()
    }

    override fun savePreset(spec: ExperimentSpec): List<ExperimentPreset> {
        val presetName = spec.experimentName.ifBlank { "Preset ${nowMillis()}" }
        val updated = (listOf(
            ExperimentPreset(
                id = "${presetName}_${nowMillis()}",
                savedAtMillis = nowMillis(),
                name = presetName,
                spec = spec,
            ),
        ) + loadPresets().filterNot { it.name == presetName }).take(maxPresets)
        preferences.edit().putString(
            KEY_PRESETS,
            storeJson.encodeToString(ListSerializer(ExperimentPreset.serializer()), updated),
        ).apply()
        return updated
    }

    override fun loadLastExportRecord(): ExportRecord? {
        return preferences.getString(KEY_LAST_EXPORT, null)?.let {
            runCatching { storeJson.decodeFromString<ExportRecord>(it) }.getOrNull()
        }
    }

    override fun saveLastExportRecord(record: ExportRecord) {
        preferences.edit().putString(
            KEY_LAST_EXPORT,
            storeJson.encodeToString(record),
        ).apply()
    }

    companion object {
        private const val PREF_NAME = "experiment_lab_store"
        private const val KEY_LATEST_SPEC = "latest_spec"
        private const val KEY_PRESETS = "presets"
        private const val KEY_LAST_EXPORT = "last_export"

        private val storeJson = Json {
            prettyPrint = false
            encodeDefaults = true
            ignoreUnknownKeys = true
        }
    }
}

class InMemoryExperimentLabStore(
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val maxPresets: Int = 5,
) : ExperimentLabStore {
    private var latestSpec: ExperimentSpec? = null
    private var presets: List<ExperimentPreset> = emptyList()
    private var lastExportRecord: ExportRecord? = null

    override fun loadLatestSpec(): ExperimentSpec? = latestSpec

    override fun saveLatestSpec(spec: ExperimentSpec) {
        latestSpec = spec
    }

    override fun loadPresets(): List<ExperimentPreset> = presets

    override fun savePreset(spec: ExperimentSpec): List<ExperimentPreset> {
        val presetName = spec.experimentName.ifBlank { "Preset ${nowMillis()}" }
        presets = (listOf(
            ExperimentPreset(
                id = "${presetName}_${nowMillis()}",
                savedAtMillis = nowMillis(),
                name = presetName,
                spec = spec,
            ),
        ) + presets.filterNot { it.name == presetName }).take(maxPresets)
        return presets
    }

    override fun loadLastExportRecord(): ExportRecord? = lastExportRecord

    override fun saveLastExportRecord(record: ExportRecord) {
        lastExportRecord = record
    }
}
