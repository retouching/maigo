package party.maigo.music.core.data.server

import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerInfo

/** A server that answered the connection check. Holds secrets, so [toString] is masked. */
class ValidatedServer(val credentials: ServerCredentials, val info: ServerInfo, val isCleartext: Boolean) {
    override fun toString(): String = "ValidatedServer(credentials=***, info=$info, isCleartext=$isCleartext)"
}
