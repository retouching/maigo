package party.maigo.music.core.network.opensubsonic

import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.network.HandshakeState
import party.maigo.music.core.network.opensubsonic.dto.CatalogEnvelopeDto
import party.maigo.music.core.network.opensubsonic.dto.CatalogResponseDto

private const val MAX_CATALOG_BYTES = 8L shl 20
private val HTTP_SUCCESS = 200..299

internal sealed interface StreamedReply {
    class Decoded(val response: CatalogResponseDto) : StreamedReply

    class Failed(val error: DomainError) : StreamedReply
}

/** The body went past [MAX_CATALOG_BYTES] while being read. */
private class ResponseTooLarge : IOException()

/**
 * Runs a call and decodes the JSON body as a stream (never held whole in memory), capped at 8 MiB.
 * Cancelling the coroutine cancels the HTTP call, which aborts the read. A transport failure is thrown as
 * [CallFailure]; every other failure is a [StreamedReply.Failed].
 */
internal class StreamedCalls(private val client: OkHttpClient, private val json: Json) {
    /*
     * The body is decoded in OkHttp's callback thread, like the ping reads its body there, not on the io
     * dispatcher: the thread is already blocked on this call's socket, and moving the decode would only add a
     * hand-off of an 8 MiB stream. The cost is one OkHttp dispatcher slot (64 in total, 5 per host) for the
     * duration of a page, which the 3 parallel pages of the sync stay well under.
     */
    suspend fun execute(request: Request): StreamedReply = suspendCancellableCoroutine { continuation ->
        val handshake = HandshakeState()
        val call = client.newCall(request.newBuilder().tag(HandshakeState::class.java, handshake).build())
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWithException(CallFailure(e, handshake.completed))
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use { continuation.resume(read(it)) }
                    } catch (e: IOException) {
                        continuation.resumeWithException(CallFailure(e, handshake.completed))
                    } catch (@Suppress("TooGenericExceptionCaught") _: RuntimeException) {
                        // Any other parser or stream quirk must still resume the continuation, or the caller hangs.
                        if (continuation.isActive) {
                            continuation.resume(
                                StreamedReply.Failed(DomainError.UnsupportedServer)
                            )
                        }
                    }
                }
            }
        )
    }

    private fun read(response: Response): StreamedReply = when {
        response.isRedirect -> StreamedReply.Failed(DomainError.RedirectNotFollowed)
        response.code !in HTTP_SUCCESS -> StreamedReply.Failed(DomainError.ServerError(response.code))
        response.body.contentLength() > MAX_CATALOG_BYTES -> StreamedReply.Failed(DomainError.ServerError())
        else -> decode(response)
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun decode(response: Response): StreamedReply = try {
        val input = CappedInputStream(response.body.byteStream(), MAX_CATALOG_BYTES)
        StreamedReply.Decoded(json.decodeFromStream<CatalogEnvelopeDto>(input).response)
    } catch (_: ResponseTooLarge) {
        StreamedReply.Failed(DomainError.ServerError())
    } catch (_: SerializationException) {
        StreamedReply.Failed(DomainError.UnsupportedServer)
    } catch (_: IllegalArgumentException) {
        StreamedReply.Failed(DomainError.UnsupportedServer)
    }
}

/** Throws [ResponseTooLarge] once more than [limit] bytes have been read. */
private class CappedInputStream(private val source: InputStream, private val limit: Long) : InputStream() {
    private var total = 0L

    override fun read(): Int {
        val value = source.read()
        if (value >= 0) count(1)
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val read = source.read(buffer, offset, length)
        if (read > 0) count(read)
        return read
    }

    override fun close() = source.close()

    private fun count(bytes: Int) {
        total += bytes
        if (total > limit) throw ResponseTooLarge()
    }
}
