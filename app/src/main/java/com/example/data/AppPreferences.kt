package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "koreksi_prefs")

data class UserSettings(
    val activeExamId: Long = 0L,
    val teacherName: String = "",
    val schoolName: String = "",
    val defaultKkm: Int = 75,
    val aiMode: AiMode = AiMode.CEPAT
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val ACTIVE_EXAM_ID = longPreferencesKey("active_exam_id")
        val TEACHER_NAME = stringPreferencesKey("teacher_name")
        val SCHOOL_NAME = stringPreferencesKey("school_name")
        val DEFAULT_KKM = intPreferencesKey("default_kkm")
        val AI_MODE = stringPreferencesKey("ai_mode")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val modeCode = prefs[Keys.AI_MODE] ?: AiMode.CEPAT.code
        UserSettings(
            activeExamId = prefs[Keys.ACTIVE_EXAM_ID] ?: 0L,
            teacherName = prefs[Keys.TEACHER_NAME] ?: "",
            schoolName = prefs[Keys.SCHOOL_NAME] ?: "",
            defaultKkm = prefs[Keys.DEFAULT_KKM] ?: 75,
            aiMode = AiMode.entries.firstOrNull { it.code == modeCode } ?: AiMode.CEPAT
        )
    }

    suspend fun setActiveExamId(id: Long) {
        context.dataStore.edit { it[Keys.ACTIVE_EXAM_ID] = id }
    }

    suspend fun setAiMode(aiMode: AiMode) {
        context.dataStore.edit { it[Keys.AI_MODE] = aiMode.code }
    }

    suspend fun updateSettings(
        teacherName: String,
        schoolName: String,
        defaultKkm: Int,
        aiMode: AiMode
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TEACHER_NAME] = teacherName.trim()
            prefs[Keys.SCHOOL_NAME] = schoolName.trim()
            prefs[Keys.DEFAULT_KKM] = defaultKkm.coerceIn(0, 100)
            prefs[Keys.AI_MODE] = aiMode.code
        }
    }
}
