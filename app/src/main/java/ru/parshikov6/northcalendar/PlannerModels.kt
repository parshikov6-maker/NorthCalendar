package ru.parshikov6.northcalendar

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local project metadata. Tasks remain in the single task store and reference projects by ID.
 */
internal data class PlannerProject(
    val id: Long,
    val name: String,
    val description: String = "",
    val color: Int = 0,
    val archived: Boolean = false
)

internal class LocalProjectStore(context: Context) {
    private val prefs = context.getSharedPreferences("north_calendar_local", Context.MODE_PRIVATE)

    fun load(): List<PlannerProject> {
        val array = runCatching { JSONArray(prefs.getString("projects", "[]")) }.getOrNull() ?: JSONArray()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val name = item.optString("name").trim()
                if (name.isBlank()) continue
                add(
                    PlannerProject(
                        id = item.optLong("id", index.toLong()),
                        name = name,
                        description = item.optString("description", ""),
                        color = item.optInt("color", 0),
                        archived = item.optBoolean("archived", false)
                    )
                )
            }
        }
    }

    fun save(projects: List<PlannerProject>) {
        val array = JSONArray()
        projects.forEach { project ->
            array.put(
                JSONObject()
                    .put("id", project.id)
                    .put("name", project.name)
                    .put("description", project.description)
                    .put("color", project.color)
                    .put("archived", project.archived)
            )
        }
        prefs.edit().putString("projects", array.toString()).apply()
    }
}
