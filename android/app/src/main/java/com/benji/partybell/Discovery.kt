package com.benji.partybell

import android.net.ConnectivityManager
import android.net.Network
import android.os.SystemClock
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.security.SecureRandom

// A game client running PartyBell on the PC, and the character logged in there, as Name@World or empty.
data class GameClient(val host: String, val port: Int, val character: String) {
    val label: String
        get() = if (character.isEmpty()) "Not logged in" else character.replace("@", " · ")
}

// Finds the PC's game clients, also after its LAN address has changed since pairing.
object Discovery {
    // Keep these in step with plugin/Beacon.cs and plugin/PhoneServer.cs.
    private const val PROBE = "PartyBell#"
    private const val REPLY = "PartyBell="
    private const val SALT_SIZE = 8
    private const val PORTS = 8
    private const val LAST_PORT = 65535
    private const val MAX_REPLY = 256
    private const val WAIT_MS = 1_500L
    private val everyone: InetAddress = InetAddress.getByAddress(byteArrayOf(-1, -1, -1, -1))
    private val random = SecureRandom()

    // Blocks for up to WAIT_MS, so call it off the main thread. Each answer that arrives is passed on with the ones before it.
    fun clients(connectivity: ConnectivityManager, settings: AppSettings, onFound: (List<GameClient>) -> Unit = {}): List<GameClient> {
        val network = connectivity.activeNetwork ?: return emptyList()
        val secret = Pairing.secret(settings.key)?.takeIf { it.isNotEmpty() } ?: return emptyList()
        // A tunnel carries no broadcasts, so the addresses from pairing are asked directly as well.
        val known = settings.hosts.mapNotNull(PcAddress::address)
        val probe = (PROBE + settings.phoneId).toByteArray(Charsets.US_ASCII) + ByteArray(SALT_SIZE).also(random::nextBytes)
        val first = settings.basePort
        val ports = first..(first + PORTS - 1).coerceAtMost(LAST_PORT)
        return try {
            DatagramSocket().use { socket ->
                network.bindSocket(socket)
                socket.broadcast = true
                for (target in broadcasts(connectivity, network) + everyone + known) {
                    for (port in ports) {
                        // One unreachable subnet shouldn't stop the probe reaching the others.
                        try {
                            socket.send(DatagramPacket(probe, probe.size, target, port))
                        } catch (_: IOException) {
                        }
                    }
                }
                listen(socket, secret, probe, known, onFound)
            }
        } catch (_: IOException) {
            emptyList()
        }
    }

    private fun broadcasts(connectivity: ConnectivityManager, network: Network): List<InetAddress> =
        connectivity.getLinkProperties(network)?.linkAddresses.orEmpty().mapNotNull { link ->
            val address = link.address as? Inet4Address ?: return@mapNotNull null
            // Shifting a Long keeps a /32 at zero host bits, where an Int shift by 32 would wrap.
            val hostBits = ((1L shl (32 - link.prefixLength)) - 1).toInt()
            val bits = ByteBuffer.wrap(address.address).int or hostBits
            InetAddress.getByAddress(ByteBuffer.allocate(4).putInt(bits).array())
        }

    // Collects until the deadline the answers only the paired PC can have sealed, one per game client.
    private fun listen(socket: DatagramSocket, secret: ByteArray, probe: ByteArray, known: List<InetAddress>, onFound: (List<GameClient>) -> Unit): List<GameClient> {
        val prefix = REPLY.toByteArray(Charsets.US_ASCII)
        val found = HashMap<Int, GameClient>()
        val deadline = SystemClock.elapsedRealtime() + WAIT_MS
        while (true) {
            val left = deadline - SystemClock.elapsedRealtime()
            if (left <= 0) break
            socket.soTimeout = left.toInt()
            val packet = DatagramPacket(ByteArray(MAX_REPLY), MAX_REPLY)
            try {
                socket.receive(packet)
            } catch (_: SocketTimeoutException) {
                break
            }
            val from = packet.address as? Inet4Address ?: continue
            if (!from.isSiteLocalAddress && !from.isLinkLocalAddress && from !in known) continue
            val reply = packet.data.copyOf(packet.length)
            if (reply.size < prefix.size || !reply.copyOf(prefix.size).contentEquals(prefix)) continue
            val character = Crypto.introduction(secret, probe, reply.copyOfRange(prefix.size, reply.size)) ?: continue
            val host = from.hostAddress ?: continue
            if (found.putIfAbsent(packet.port, GameClient(host, packet.port, character)) == null) onFound(sorted(found))
        }
        return sorted(found)
    }

    private fun sorted(found: Map<Int, GameClient>) = found.values.sortedBy { it.port }
}
