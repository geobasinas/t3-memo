package dev.t3memo.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.store by preferencesDataStore("settings")

@Serializable
data class Project(val id: String, val name: String)

@Serializable
data class AgentModel(val instanceId: String, val model: String, val label: String) {
    val key get() = "$instanceId/$model"
}

data class Settings(
    val theme: String = "system",
    val serverUrl: String = "",
    val wifiOnly: Boolean = true,
    val reviewBeforeSend: Boolean = true,
    val activeModel: String = "",
    val runtimeMode: String = "approval-required",
    val projectId: String = "",
    val projects: List<Project> = emptyList(),
    val agentModelKey: String = "",
    val agentModels: List<AgentModel> = emptyList(),
) {
    val project get() = projects.firstOrNull { it.id == projectId }
    val agentModel get() = agentModels.firstOrNull { it.key == agentModelKey }
}

class Prefs(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    val flow: Flow<Settings> = context.store.data.map { p ->
        Settings(
            theme = p[THEME] ?: "system",
            serverUrl = p[SERVER_URL] ?: "",
            wifiOnly = p[WIFI_ONLY] ?: true,
            reviewBeforeSend = p[REVIEW] ?: true,
            activeModel = p[ACTIVE_MODEL] ?: "",
            runtimeMode = p[RUNTIME_MODE] ?: "approval-required",
            projectId = p[PROJECT_ID] ?: "",
            projects = p[PROJECTS]?.let { runCatching { json.decodeFromString<List<Project>>(it) }.getOrNull() }
                ?: emptyList(),
            agentModelKey = p[AGENT_MODEL] ?: "",
            agentModels = p[AGENT_MODELS]?.let { runCatching { json.decodeFromString<List<AgentModel>>(it) }.getOrNull() }
                ?: emptyList(),
        )
    }

    suspend fun get(): Settings = flow.first()

    suspend fun setTheme(v: String) = context.store.edit { it[THEME] = v }
    suspend fun setServerUrl(v: String) = context.store.edit { it[SERVER_URL] = v }
    suspend fun setWifiOnly(v: Boolean) = context.store.edit { it[WIFI_ONLY] = v }
    suspend fun setReviewBeforeSend(v: Boolean) = context.store.edit { it[REVIEW] = v }
    suspend fun setActiveModel(v: String) = context.store.edit { it[ACTIVE_MODEL] = v }
    suspend fun setRuntimeMode(v: String) = context.store.edit { it[RUNTIME_MODE] = v }
    suspend fun setProjectId(v: String) = context.store.edit { it[PROJECT_ID] = v }
    suspend fun setProjects(v: List<Project>) = context.store.edit { it[PROJECTS] = json.encodeToString(v) }
    suspend fun setAgentModelKey(v: String) = context.store.edit { it[AGENT_MODEL] = v }
    suspend fun setAgentModels(v: List<AgentModel>) = context.store.edit { it[AGENT_MODELS] = json.encodeToString(v) }

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val SERVER_URL = stringPreferencesKey("server_url")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val REVIEW = booleanPreferencesKey("review_before_send")
        val ACTIVE_MODEL = stringPreferencesKey("active_model")
        val RUNTIME_MODE = stringPreferencesKey("runtime_mode")
        val PROJECT_ID = stringPreferencesKey("project_id")
        val PROJECTS = stringPreferencesKey("projects")
        val AGENT_MODEL = stringPreferencesKey("agent_model")
        val AGENT_MODELS = stringPreferencesKey("agent_models")
    }
}
