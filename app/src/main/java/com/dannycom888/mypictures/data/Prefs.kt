package com.dannycom888.mypictures.data

import android.content.Context
import android.content.SharedPreferences
import com.dannycom888.mypictures.model.SortKey

/**
 * All app-internal state: favorites, hidden albums, sort prefs, grid
 * columns, slideshow interval, SAF root uri. Nothing here ever touches
 * a photo file — these are marks in SharedPreferences only.
 */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("mypictures", Context.MODE_PRIVATE)

    var favorites: Set<String>
        get() = sp.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()
        set(value) { sp.edit().putStringSet("favorites", value).apply() }

    var hiddenAlbums: Set<String>
        get() = sp.getStringSet("hidden_albums", emptySet())?.toSet() ?: emptySet()
        set(value) { sp.edit().putStringSet("hidden_albums", value).apply() }

    var showHidden: Boolean
        get() = sp.getBoolean("show_hidden", false)
        set(value) { sp.edit().putBoolean("show_hidden", value).apply() }

    var albumSortKey: SortKey
        get() = if (sp.getString("album_sort", "DATE") == "NAME") SortKey.NAME else SortKey.DATE
        set(value) { sp.edit().putString("album_sort", value.name).apply() }

    var albumSortAscending: Boolean
        get() = sp.getBoolean("album_sort_asc", false)
        set(value) { sp.edit().putBoolean("album_sort_asc", value).apply() }

    var photoSortKey: SortKey
        get() = if (sp.getString("photo_sort", "DATE") == "NAME") SortKey.NAME else SortKey.DATE
        set(value) { sp.edit().putString("photo_sort", value.name).apply() }

    var photoSortAscending: Boolean
        get() = sp.getBoolean("photo_sort_asc", true)
        set(value) { sp.edit().putBoolean("photo_sort_asc", value).apply() }

    /** Grid columns inside an album: 3 / 4 / 5. */
    var gridColumns: Int
        get() = sp.getInt("grid_columns", 3)
        set(value) { sp.edit().putInt("grid_columns", value.coerceIn(3, 5)).apply() }

    /** Home page layout: "list" or "grid". */
    var homeMode: String
        get() = sp.getString("home_mode", "list") ?: "list"
        set(value) { sp.edit().putString("home_mode", value).apply() }

    /** Slideshow interval seconds: 3 / 5 / 10. */
    var slideshowSeconds: Int
        get() = sp.getInt("slideshow_seconds", 5)
        set(value) { sp.edit().putInt("slideshow_seconds", value).apply() }

    /** Persisted SAF tree uri string for the user-picked root folder. */
    var safRootUri: String?
        get() = sp.getString("saf_root_uri", null)
        set(value) { sp.edit().putString("saf_root_uri", value).apply() }
}
