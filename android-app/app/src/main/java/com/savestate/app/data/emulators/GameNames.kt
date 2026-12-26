package com.savestate.app.data.emulators

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import org.json.JSONObject

/** Names of the games by their id, from the lists that come with the app. */
@SuppressLint("StaticFieldLeak") // It is the context of the application, which lives as long as this.
object GameNames {

    private var context: Context? = null

    private val pspNames by lazy { load("psp_game_database.json") }
    private val switchNames by lazy { load("switch_game_database.json") }

    /** The lists are read later, by the first scan that needs them. */
    fun init(context: Context) {
        this.context = context.applicationContext
    }

    /** @param discId "ULUS10041" */
    fun psp(discId: String): String? = pspNames[discId.uppercase()]

    /** @param titleId 16 hexadecimal digits */
    fun switch(titleId: String): String? = switchNames[titleId.uppercase()]

    private fun load(asset: String): Map<String, String> = try {
        val text = context?.assets?.open(asset)?.bufferedReader()?.use { it.readText() } ?: "{}"
        // {id: name}, or the same inside "games"
        val root = JSONObject(text)
        val games = root.optJSONObject("games") ?: root
        games.keys().asSequence().associate { it.uppercase() to games.getString(it) }
    } catch (e: Exception) {
        Log.e("GameNames", "$asset cannot be read: ${e.message}")
        emptyMap()
    }
}
