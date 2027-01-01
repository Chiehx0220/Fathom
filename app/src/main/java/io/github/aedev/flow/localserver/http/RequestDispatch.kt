package io.github.aedev.flow.localserver.http

import io.github.aedev.flow.localserver.Pairing
import io.github.aedev.flow.localserver.api.sendJson
import io.github.aedev.flow.localserver.control.REMOTE_PATH
import io.github.aedev.flow.localserver.control.RemoteSockets
import io.github.aedev.flow.localserver.phone.PhoneData
import io.github.aedev.flow.localserver.serverLog
import io.github.aedev.flow.localserver.source.ContentSource
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.plugins.compression.Compression
import io.ktor.server.plugins.compression.gzip
import io.ktor.server.plugins.compression.matchContentType
import io.ktor.server.plugins.compression.minimumSize
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.request.receiveParameters
import io.ktor.server.routing.Route
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.util.AttributeKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.util.concurrent.ExecutorService

private const val PING_PERIOD_MS = 30_000L

private val PREFLIGHT_HEADERS =
    mapOf(
        "Access-Control-Allow-Origin" to "*",
        "Access-Control-Allow-Methods" to "GET, POST, OPTIONS",
        "Access-Control-Allow-Headers" to "*",
        "Access-Control-Expose-Headers" to "*",
        "Access-Control-Max-Age" to "86400",
    )

/** Third-party bytes: CSP sandbox, nosniff. */
private val RELAY_HEADERS =
    mapOf(
        "Content-Security-Policy" to "sandbox",
        "X-Content-Type-Options" to "nosniff",
    )

private val CONTEXT = AttributeKey<RequestContext>("RequestContext")

/** Request pipeline: network gate, header guard, pairing gate, [LOCAL_ROUTES]; blocking on [executor]. */
internal fun Application.installLocalServer(
    phone: PhoneData,
    executor: ExecutorService,
    pairing: Pairing,
    sockets: RemoteSockets,
    source: ContentSource,
) {
    install(WebSockets) {
        pingPeriodMillis = PING_PERIOD_MS
        timeoutMillis = PING_PERIOD_MS
    }
    install(Compression) {
        gzip {
            minimumSize(512)
            matchContentType(ContentType.Text.Any, ContentType.Application.Json, ContentType.Application.JavaScript)
        }
    }
    val blocking = executor.asCoroutineDispatcher()
    intercept(ApplicationCallPipeline.Call) {
        val context =
            RequestContext(
                InetAddress.getByName(call.request.local.remoteAddress),
                phone,
                pairing,
                source,
                call.request.path(),
                call.headerMap(),
            )
        call.attributes.put(CONTEXT, context)
        if (withContext(blocking) { admit(call, context) }) return@intercept
        finish()
    }
    routing {
        webSocket(REMOTE_PATH) { sockets.serve(this) }
        webSocket(EVENTS_PATH) { serveEvents(this, appChangeTopics(phone)) }
        mount(LOCAL_ROUTES, blocking)
    }
}

private fun ApplicationCall.headerMap() = request.headers.entries().associate { (name, values) -> name.lowercase() to values.first() }

private fun ApplicationCall.query(form: Map<String, String>) =
    Query(request.queryParameters.entries().associate { (name, values) -> name to values.last() } + form)

/** True: route; false: answered. */
private suspend fun admit(
    call: ApplicationCall,
    context: RequestContext,
): Boolean {
    val reply = KtorReply(call)
    val request = call.request
    val method = request.httpMethod.value
    val path = request.path()
    // Path only: queries carry addresses and the remote release code.
    serverLog("Request: $method $path")

    if (!isLocalNetworkAddress(context.peer)) {
        serverLog("Refused a peer outside the local network")
        reply.send(403, OUTSIDE_NETWORK_REFUSAL, "text/plain; charset=UTF-8")
        return false
    }
    val headers = context.headers
    val refusal = refusalFor(method, path, headers)
    if (refusal != null) {
        serverLog("Refused $method $path: $refusal")
        reply.send(403, refusal, "text/plain; charset=UTF-8")
        return false
    }
    if (!context.admits(reply, path, headers)) return false
    if (path in SOCKET_PATHS && !isAllowedWebSocketOrigin(headers["origin"], headers["host"])) {
        serverLog("Refused WebSocket from origin ${headers["origin"]}")
        reply.send(403, "Forbidden: this page is not the server's own", "text/plain; charset=UTF-8")
        return false
    }
    if (method == "OPTIONS" && path !in SOCKET_PATHS) {
        reply.sendBytes(204, ByteArray(0), "text/plain", PREFLIGHT_HEADERS)
        return false
    }
    return true
}

/** Route caller scope: local page, own page, or cross-origin media. */
internal enum class Access { ANY, OWN_PAGE, CROSS_ORIGIN }

internal class RouteSpec(
    val path: String,
    val json: Boolean,
    val access: Access,
    val handler: Handler,
)

/** Route declarations; guard path sets from [specs]. */
internal class RouteTable {
    val specs = mutableListOf<RouteSpec>()

    /** Raw reply; text failures. */
    fun page(
        path: String,
        access: Access = Access.ANY,
        handler: Handler,
    ) {
        specs += RouteSpec(path, json = false, access, handler)
    }

    /** [handler] JSON result and failures. Closed to other sites unless [access] opens it. */
    inline fun <reified T> api(
        path: String,
        access: Access = Access.OWN_PAGE,
        crossinline handler: suspend RequestContext.(Query) -> T,
    ) {
        specs +=
            RouteSpec(path, json = true, access) { reply, params ->
                phone.ensureFlowNeuroInitialized()
                reply.sendJson(handler(params))
            }
    }
}

/** Route mounting; handlers on [blocking]. */
internal fun Route.mount(
    specs: List<RouteSpec>,
    blocking: CoroutineDispatcher,
) {
    for (spec in specs) {
        route(spec.path) {
            handle {
                val context = call.attributes[CONTEXT]
                // POST form fields: parameters kept out of the address and the log.
                val form =
                    if (call.request.httpMethod == HttpMethod.Post) {
                        call.receiveParameters().entries().associate { (name, values) -> name to values.last() }
                    } else {
                        emptyMap()
                    }
                if (spec.access == Access.CROSS_ORIGIN) {
                    RELAY_HEADERS.forEach { (name, value) -> call.response.headers.append(name, value) }
                }
                withContext(blocking) { runHandler(call, context, spec.json, spec.handler, form) }
            }
        }
    }
}

private suspend fun runHandler(
    call: ApplicationCall,
    context: RequestContext,
    json: Boolean,
    handler: Handler,
    form: Map<String, String>,
) {
    val reply = KtorReply(call)
    try {
        handler(context, reply, call.query(form))
    } catch (e: ApiFailure) {
        if (!call.response.isCommitted) reply.send(e.code, e.body, "application/json")
    } catch (e: BadRequestException) {
        failure(call, reply, json, 400, e)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        serverLog("Error during route handling: $e")
        failure(call, reply, json, 500, e)
    }
}

private suspend fun failure(
    call: ApplicationCall,
    reply: Reply,
    json: Boolean,
    code: Int,
    cause: Exception,
) {
    if (call.response.isCommitted) return
    val (body, type) = failureBody(json, code, cause.message)
    reply.send(code, body, type)
}
