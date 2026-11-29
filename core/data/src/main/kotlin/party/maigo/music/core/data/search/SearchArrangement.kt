package party.maigo.music.core.data.search

import party.maigo.music.core.common.text.SearchNormalizer
import party.maigo.music.core.model.search.SearchFilter
import party.maigo.music.core.model.search.SearchResults
import party.maigo.music.core.model.search.SearchSort

/**
 * The results the screen shows for a [filter] and a [sort]: pure, so the caller applies them to the last results
 * without a new search. A filter empties the other kinds. `Relevance` keeps the order received; `AToZ` sorts by
 * normalized name, then id; `Year` by year, newest first, no year last, then name (artists have no year: A-Z).
 */
fun SearchResults.arranged(filter: SearchFilter, sort: SearchSort): SearchResults {
    fun <T> List<T>.keep(kind: SearchFilter) = if (filter == SearchFilter.All || filter == kind) this else emptyList()
    return copy(
        tracks = tracks.keep(SearchFilter.Tracks).sorted(sort, { it.id }, { it.title }, { it.year }),
        artists = artists.keep(SearchFilter.Artists).sorted(sort, { it.id }, { it.name }, { null }),
        albums = albums.keep(SearchFilter.Albums).sorted(sort, { it.id }, { it.name }, { it.year })
    )
}

private fun <T> List<T>.sorted(sort: SearchSort, id: (T) -> String, name: (T) -> String, year: (T) -> Int?): List<T> {
    val byName = compareBy<T> { SearchNormalizer.normalize(name(it)) }.thenBy(id)
    return when (sort) {
        SearchSort.Relevance -> this
        SearchSort.AToZ -> sortedWith(byName)
        SearchSort.Year -> sortedWith(compareByDescending<T> { year(it) ?: Int.MIN_VALUE }.then(byName))
    }
}
