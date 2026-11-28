package party.maigo.music.core.data.server

import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.common.SecretStore
import party.maigo.music.core.common.flatMap
import party.maigo.music.core.data.connectivity.ConnectivityMonitor
import party.maigo.music.core.database.dao.ServerDao
import party.maigo.music.core.database.toStorageError
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.Server
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerType
import party.maigo.music.core.network.MusicProvider

class DefaultServerRepository
@Suppress("LongParameterList")
@Inject
constructor(
    private val dao: ServerDao,
    private val secretStore: SecretStore,
    private val provider: MusicProvider,
    private val connectivity: ConnectivityMonitor,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider,
    private val logger: AppLogger
) : ServerRepository {
    override fun observeCurrentServer(): Flow<ServerState> = dao.observeFirst()
        .map { entity -> if (entity == null) ServerState.None else ServerState.Present(entity.toDomain()) }
        .onStart { emit(ServerState.Loading) }
        .catch { e ->
            logFailure("Cannot read the current server", e)
            emit(ServerState.Failed(e.toStorageError()))
        }

    override suspend fun credentials(serverId: String): AppResult<ServerCredentials> = withContext(dispatchers.io) {
        try {
            val bytes = secretStore.read(credentialsKey(serverId))
            if (bytes == null) {
                logger.error(TAG, "Credentials are missing for a stored server")
                AppResult.Failure(DomainError.StorageError)
            } else {
                AppResult.Success(StoredCredentials.decode(bytes).toCredentials())
            }
        } catch (e: IllegalArgumentException) {
            // Includes SerializationException, whose message embeds the JSON input (never logged).
            logFailure("The stored credentials are unreadable", e)
            AppResult.Failure(DomainError.StorageError)
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            rethrowCancellation(e)
            logFailure("Cannot read the stored credentials", e)
            AppResult.Failure(DomainError.StorageError)
        }
    }

    override suspend fun validate(baseUrl: String, username: String, password: String): AppResult<ValidatedServer> =
        UrlNormalizer.normalize(baseUrl).flatMap { url ->
            if (!connectivity.isOnline()) {
                AppResult.Failure(DomainError.NetworkUnavailable)
            } else {
                val credentials = ServerCredentials(url, username, password)
                when (val result = provider.ping(credentials)) {
                    is AppResult.Success ->
                        AppResult.Success(ValidatedServer(credentials, result.value, url.startsWith("http://")))
                    is AppResult.Failure -> result
                }
            }
        }

    override suspend fun addServer(validated: ValidatedServer, name: String): AppResult<Server> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return AppResult.Failure(DomainError.InvalidConfig)
        val info = validated.info
        val server = Server(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            type = ServerType.OPEN_SUBSONIC,
            serverType = info.serverType,
            serverVersion = info.serverVersion,
            apiVersion = info.apiVersion,
            openSubsonic = info.openSubsonic
        )
        return withContext(dispatchers.io) { store(server, validated.credentials) }
    }

    private suspend fun store(server: Server, credentials: ServerCredentials): AppResult<Server> {
        val key = credentialsKey(server.id)
        val written = try {
            secretStore.write(key, StoredCredentials.from(credentials).encode())
            true
        } catch (e: CancellationException) {
            withContext(NonCancellable) { rollback(key) }
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            logFailure("Cannot store the credentials", e)
            // The write may have persisted before failing.
            withContext(NonCancellable) { rollback(key) }
            false
        }
        return if (written && insert(server, key)) {
            AppResult.Success(server)
        } else {
            AppResult.Failure(DomainError.StorageError)
        }
    }

    /**
     * Inserts the row, or removes the credentials stored under [key] and returns false. The insert and
     * the rollback are not cancellable, so a committed row never loses its credentials. A cancellation
     * that arrived meanwhile is rethrown afterwards.
     */
    private suspend fun insert(server: Server, key: String): Boolean {
        val inserted = withContext(NonCancellable) {
            try {
                dao.insert(server.toEntity(clock.nowEpochMillis()))
                true
            } catch (e: CancellationException) {
                rollback(key)
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                logFailure("Cannot store the server, rolling the credentials back", e)
                rollback(key)
                false
            }
        }
        currentCoroutineContext().ensureActive()
        return inserted
    }

    private suspend fun rollback(key: String) {
        try {
            secretStore.delete(key)
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            logFailure("Cannot remove the credentials after a failure", e)
        }
    }

    /** Logs the exception type only: messages of storage and decoding errors can echo secrets. */
    private fun logFailure(message: String, e: Throwable) {
        logger.error(TAG, "$message (${e::class.java.simpleName})")
    }

    private fun rethrowCancellation(e: Exception) {
        if (e is CancellationException) throw e
    }

    private fun credentialsKey(serverId: String) = "server/$serverId/credentials"

    private companion object {
        const val TAG = "ServerRepository"
    }
}
