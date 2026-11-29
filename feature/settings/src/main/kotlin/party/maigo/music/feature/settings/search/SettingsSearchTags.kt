package party.maigo.music.feature.settings.search

/** Test tags of the settings search. */
object SettingsSearchTags {
    const val RESULTS = "settings_search_results"
    const val EMPTY = "settings_search_empty"

    fun result(id: String): String = "settings_result_$id"
}
