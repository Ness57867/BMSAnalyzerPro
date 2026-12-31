package com.bmsanalyzer.pro.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class ErrorDefinition(val code: String, val title: String, val description: String, val severity: String, val recommendation: String, val manufacturer: String = "Universal")

class ErrorDictionary(context: Context) {
    private val prefs = context.getSharedPreferences("error_dictionary", Context.MODE_PRIVATE)
    fun all(): List<ErrorDefinition> {
        val arr = JSONArray(prefs.getString("items", "[]"))
        return (0 until arr.length()).map { i -> arr.getJSONObject(i).let { ErrorDefinition(it.optString("code"), it.optString("title"), it.optString("description"), it.optString("severity", "Advertencia"), it.optString("recommendation"), it.optString("manufacturer", "Universal")) } }
    }
    fun save(item: ErrorDefinition) {
        write(all().filterNot { it.code.equals(item.code, true) } + item)
    }
    fun replace(originalCode: String, item: ErrorDefinition) =
        write(all().filterNot { it.code.equals(originalCode, true) || it.code.equals(item.code, true) } + item)
    fun delete(code: String) = write(all().filterNot { it.code.equals(code, true) })
    private fun write(items: List<ErrorDefinition>) {
        val arr = JSONArray(); items.forEach { e -> arr.put(JSONObject().put("code", e.code.uppercase()).put("title", e.title).put("description", e.description).put("severity", e.severity).put("recommendation", e.recommendation).put("manufacturer", e.manufacturer)) }
        prefs.edit().putString("items", arr.toString()).apply()
    }
    fun lookup(code: String) = all().firstOrNull { it.code.equals(code.trim(), true) }
}
