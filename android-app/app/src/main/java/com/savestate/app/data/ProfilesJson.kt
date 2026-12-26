package com.savestate.app.data

import com.savestate.app.data.model.GameProfile
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The content of profiles.json: a list of profiles. No Android types here. */
object ProfilesJson {

    /** A profile and the JSON it comes from, which can have keys that this version does not know. */
    class Entry(val profile: GameProfile, val json: JSONObject)

    /** @param isHealthy false when something in the text could not be read. */
    class Parsed(val entries: List<Entry>, val isHealthy: Boolean)

    /** Never throws: a damaged entry is skipped, and the good ones are kept. */
    fun parse(text: String): Parsed {
        val array = try {
            JSONArray(text)
        } catch (e: JSONException) {
            // For example a file cut in the middle
            return Parsed(findProfilesIn(text), isHealthy = false)
        }
        val entries = (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let(::toEntry) }
        return Parsed(entries, isHealthy = entries.size == array.length())
    }

    /** @param originals profile id -> JSON read before; its unknown keys are written again. */
    fun write(profiles: List<GameProfile>, originals: Map<String, JSONObject>): String {
        val array = JSONArray()
        for (profile in profiles) array.put(toJson(profile, originals[profile.id]))
        return array.toString(2)
    }

    /** All of [first], then the ones of [second] whose id is not in [first]. */
    fun merge(first: List<GameProfile>, second: List<GameProfile>): List<GameProfile> {
        val ids = first.map { it.id }.toSet()
        return first + second.filter { it.id !in ids }
    }

    /** Looks for complete profiles in a text that is not valid JSON as a whole. */
    private fun findProfilesIn(text: String): List<Entry> {
        val found = ArrayList<Entry>()
        var start = text.indexOf('{')
        while (start >= 0) {
            val end = endOfObject(text, start)
            val entry = if (end == null) null else try {
                toEntry(JSONObject(text.substring(start, end)))
            } catch (e: JSONException) {
                null
            }
            if (entry != null) found += entry
            start = text.indexOf('{', if (entry != null && end != null) end else start + 1)
        }
        return found.distinctBy { it.profile.id }
    }

    /** Position after the bracket that closes the one at [start], or null if it is not there. */
    private fun endOfObject(text: String, start: Int): Int? {
        var depth = 0
        var inString = false
        var i = start
        while (i < text.length) {
            when (text[i]) {
                '\\' -> if (inString) i++ // the next character is not special
                '"' -> inString = !inString
                '{' -> if (!inString) depth++
                '}' -> if (!inString && --depth == 0) return i + 1
            }
            i++
        }
        return null
    }

    /** Returns null when one of the values that a profile cannot do without is missing. */
    private fun toEntry(json: JSONObject): Entry? {
        return Entry(
            GameProfile(
                id = json.text("id")?.ifBlank { null } ?: return null,
                name = json.text("name") ?: return null,
                emulator = json.text("emulator") ?: return null,
                savePath = json.text("savePath")?.ifBlank { null } ?: return null,
                parentPath = json.text("parentPath"),
                backupCount = json.optInt("backupCount", 0),
                lastBackup = json.text("lastBackup"),
                isFavorite = json.optBoolean("isFavorite", false),
                iconResId = json.optInt("iconResId", 0).takeIf { it != 0 },
                gameFilePrefix = json.text("gameFilePrefix"),
                requiresRoot = json.optBoolean("requiresRoot", false),
                saveOwner = json.text("saveOwner")
            ),
            json
        )
    }

    private fun toJson(profile: GameProfile, original: JSONObject?): JSONObject {
        val json = if (original == null) JSONObject() else JSONObject(original.toString())
        fun set(key: String, value: Any?) {
            if (value == null) json.remove(key) else json.put(key, value)
        }
        set("id", profile.id)
        set("name", profile.name)
        set("emulator", profile.emulator)
        set("savePath", profile.savePath)
        set("parentPath", profile.parentPath)
        set("backupCount", profile.backupCount)
        set("lastBackup", profile.lastBackup)
        set("isFavorite", profile.isFavorite)
        set("iconResId", profile.iconResId)
        set("gameFilePrefix", profile.gameFilePrefix)
        set("requiresRoot", if (profile.requiresRoot) true else null)
        set("saveOwner", profile.saveOwner)
        return json
    }

    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else get(key).toString()
}
