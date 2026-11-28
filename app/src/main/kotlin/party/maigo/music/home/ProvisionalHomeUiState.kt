package party.maigo.music.home

import androidx.compose.runtime.Immutable

/** The current server, as shown by the provisional home. Null fields are not shown. */
@Immutable
data class ProvisionalHomeUiState(
    val name: String = "",
    val address: String? = null,
    val username: String? = null,
    val version: String? = null
)
