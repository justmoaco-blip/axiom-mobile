package com.danielealbano.androidremotecontrolmcp.services.remote

import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * Which routes are safe to use. A relay route is end-to-end encrypted whatever carries it. A
 * direct route is only as private as the network under it: without TLS everything, the password
 * included, crosses that network in the clear, so it is allowed inside private networks only.
 * Pure.
 */
object RoutePolicy {
    const val NEEDS_TLS = "This is a public internet address and must use encryption. Enable encrypted transport or pair by QR code. Unencrypted connections are only allowed for local-network or private mesh-network addresses."
    private const val OCTETS = 4

    /** Unique-local and link-local prefixes. */
    private val PRIVATE_V6 = listOf("fc", "fd", "fe80")
    private const val OCTET_MAX = 255
    private val IPV4 = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    /** Why [route] must not be used, or null when it may. */
    fun refusal(route: Route): String? {
        val safe = route.kind == Route.RELAY || route.tls || isPrivate(hostOf(route.endpoint))
        return if (safe) null else NEEDS_TLS
    }

    fun hostOf(endpoint: String): String = endpoint.substringBeforeLast(':').removePrefix("[").removeSuffix("]")

    /**
     * True for an address that only exists inside a private network: loopback, a LAN, link-local,
     * or the ranges overlay networks hand out (Tailscale's 100.64/10, IPv6 unique-local). A name
     * is never private: where it points is decided by whoever answers DNS.
     */
    fun isPrivate(host: String): Boolean {
        val octets = IPV4.matchEntire(host)?.groupValues?.drop(1)
        val v4 = octets?.map { it.toInt() }
        val lower = host.lowercase()
        return when {
            v4 != null -> v4.size == OCTETS && v4.all { it <= OCTET_MAX } && privateV4(v4[0], v4[1])
            ':' in lower -> lower == "::1" || PRIVATE_V6.any { lower.startsWith(it) }
            else -> lower == "localhost"
        }
    }

    /** The address blocks of RFC 1918 (private), 6598 (carrier and overlay networks) and 3927 (link-local). */
    private fun privateV4(
        a: Int,
        b: Int,
    ): Boolean {
        val lan = a == NET_10 || (a == NET_172 && b in NET_172_FROM..NET_172_TO) || (a == NET_192 && b == NET_192_168)
        val overlay = a == NET_100 && b in NET_100_FROM..NET_100_TO
        return lan || overlay || a == LOOPBACK || (a == LINK_LOCAL && b == LINK_LOCAL_B)
    }

    private const val NET_10 = 10
    private const val LOOPBACK = 127
    private const val NET_172 = 172
    private const val NET_172_FROM = 16
    private const val NET_172_TO = 31
    private const val NET_192 = 192
    private const val NET_192_168 = 168
    private const val NET_100 = 100
    private const val NET_100_FROM = 64
    private const val NET_100_TO = 127
    private const val LINK_LOCAL = 169
    private const val LINK_LOCAL_B = 254
}

/** What a failed attempt to reach a computer looked like. */
data class LinkFailure(
    val route: Route,
    val error: Throwable? = null,
    /** The HTTP status the computer (or relay) answered the upgrade with, 0 for none. */
    val httpCode: Int = 0,
    /** True when some VPN app holds the phone's traffic right now. */
    val vpnActive: Boolean = false,
)

/** Says, in words a person can act on, why a computer could not be reached. Pure. */
object LinkDiagnosis {
    const val WRONG_PASSWORD = "The pairing password is incorrect, or this computer no longer recognises it."
    const val NOT_PAIRED = "This computer no longer recognises this pairing. Pair it again from the computer."
    const val NO_SUCH_NAME = "This address could not be found (DNS lookup failed). Check the address and your phone’s internet connection."
    const val CERTIFICATE = "The encrypted connection certificate is invalid: the address may not match the certificate, or the certificate may not be trusted."
    const val VPN_CONFLICT = "Could not connect. A VPN-style app is active on the phone, but this address is on a private mesh network. Proxy and mesh-network apps may conflict. Close one of them or use a public relay such as QR pairing or frp."
    const val CLOSED_PORT = "Could not reach this port. The computer may be off or asleep, Paseo may not be running, or a firewall may be blocking the connection."
    const val NO_ANSWER = "The computer did not respond. It may be off or asleep, or Paseo may not be running."
    private const val UNAUTHORIZED = 401
    private const val FORBIDDEN = 403

    /** A refusal is final (the pairing no longer holds); anything else is worth trying again. */
    fun isRefusal(failure: LinkFailure): Boolean = failure.httpCode == UNAUTHORIZED || failure.httpCode == FORBIDDEN

    fun explain(failure: LinkFailure): String {
        val direct = failure.route.kind == Route.DIRECT
        val inside = direct && RoutePolicy.isPrivate(RoutePolicy.hostOf(failure.route.endpoint))
        val unreachable = failure.error is ConnectException || failure.error is SocketTimeoutException
        return when {
            isRefusal(failure) -> if (direct) WRONG_PASSWORD else NOT_PAIRED
            failure.error is UnknownHostException -> NO_SUCH_NAME
            failure.error is SSLException -> CERTIFICATE
            unreachable && inside && failure.vpnActive -> VPN_CONFLICT
            unreachable -> CLOSED_PORT
            else -> NO_ANSWER
        }
    }
}
