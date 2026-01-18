package com.example.bibman

import android.content.Context
import com.example.bibman.data.repositories.LibraryRepository
import com.example.bibman.model.Library
import androidx.core.content.edit

/**
 * Settings helper that delegates library management to LibraryRepository.
 * Kept for backward compatibility during migration.
 */
object SettingsHelper {

    private const val PREFS_NAME = "bibman_prefs"
    private const val KEY_SAVED_SEARCHES = "saved_searches"
    private const val KEY_DISPLAY_SCALE = "display_scale"
    private const val KEY_EINK_MODE = "eink_mode"
    private const val KEY_EINK_MODE_MANUAL = "eink_mode_manual"

    @Deprecated("Use getDefaultLibrary(context)?.dropboxPath", ReplaceWith("LibraryRepository(context).getDefaultLibrary()?.dropboxPath"))
    fun getBibManLibraryPath(context: Context): String? {
        return LibraryRepository(context).getDefaultLibrary()?.dropboxPath
    }

    // ========== Delegate to LibraryRepository ==========

    fun getLibraries(context: Context): List<Library> {
        return LibraryRepository(context).getLibraries()
    }

    fun addLibrary(context: Context, library: Library): Boolean {
        return LibraryRepository(context).addLibrary(library)
    }

    fun removeLibrary(context: Context, libraryId: String): Boolean {
        return LibraryRepository(context).removeLibrary(libraryId)
    }

    fun updateLibrary(context: Context, library: Library): Boolean {
        return LibraryRepository(context).updateLibrary(library)
    }

    fun setCurrentLibraryId(context: Context, libraryId: String) {
        LibraryRepository(context).setCurrentLibraryId(libraryId)
    }

    fun getCurrentLibrary(context: Context): Library? {
        return LibraryRepository(context).getCurrentLibrary()
    }

    // ========== Saved Searches (simple SharedPreferences-backed store) ==========
    fun getSavedSearches(context: Context): List<com.example.bibman.model.SavedSearch> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SAVED_SEARCHES, "[]") ?: "[]"
        val arr = org.json.JSONArray(raw)
        val out = mutableListOf<com.example.bibman.model.SavedSearch>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            val name = o.optString("name")
            val query = o.optString("query")
            val fieldsArr = o.optJSONArray("fields")
            val fields = mutableListOf<String>()
            if (fieldsArr != null) {
                for (j in 0 until fieldsArr.length()) fields.add(fieldsArr.optString(j))
            }
            out.add(com.example.bibman.model.SavedSearch(id = id, name = name, query = query, fields = fields))
        }
        return out
    }

    fun addSavedSearch(context: Context, search: com.example.bibman.model.SavedSearch) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SAVED_SEARCHES, "[]") ?: "[]"
        val arr = org.json.JSONArray(raw)
        val o = org.json.JSONObject()
        o.put("id", search.id)
        o.put("name", search.name)
        o.put("query", search.query)
        val fa = org.json.JSONArray()
        search.fields.forEach { fa.put(it) }
        o.put("fields", fa)
        arr.put(o)
        prefs.edit { putString(KEY_SAVED_SEARCHES, arr.toString()) }
    }

    fun removeSavedSearch(context: Context, id: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SAVED_SEARCHES, "[]") ?: "[]"
        val arr = org.json.JSONArray(raw)
        val out = org.json.JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") != id) out.put(o)
        }
        prefs.edit { putString(KEY_SAVED_SEARCHES, out.toString()) }
    }

    fun getDisplayScale(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_DISPLAY_SCALE, "normal") ?: "normal"
    }

    fun setDisplayScale(context: Context, scale: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit { putString(KEY_DISPLAY_SCALE, scale) }
    }

    fun getEInkMode(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val manual = prefs.getBoolean(KEY_EINK_MODE_MANUAL, false)
        return if (manual) {
            prefs.getBoolean(KEY_EINK_MODE, false)
        } else {
            // Auto-detect e-ink devices by heuristics (manufacturer/model keywords)
            isEInkDevice()
        }
    }

    fun setEInkMode(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit {
            putBoolean(KEY_EINK_MODE, enabled)
            putBoolean(KEY_EINK_MODE_MANUAL, true)
        }
    }

    fun clearEInkModeOverride(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit { remove(KEY_EINK_MODE); remove(KEY_EINK_MODE_MANUAL) }
    }

    private fun isEInkDevice(): Boolean {
        val manu = android.os.Build.MANUFACTURER.lowercase()
        val model = android.os.Build.MODEL.lowercase()
        val keywords = listOf("onyx", "boox", "remarkable", "reMarkable".lowercase(), "kobo", "pocketbook", "inkplate", "eink", "ereader")
        if (keywords.any { manu.contains(it) || model.contains(it) }) return true
        return false
    }
}
