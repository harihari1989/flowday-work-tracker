package com.flowday.app

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class NearbyFlowdayDevice(
    val id: String,
    val name: String,
    val host: java.net.InetAddress,
    val port: Int,
)

/**
 * Same-Wi-Fi, serverless sync. NSD only discovers a peer on the LAN; task bytes travel over
 * one direct TCP socket protected by ephemeral ECDH and code-authenticated AES-GCM.
 */
class LocalPeerSync(context: Context) {
    private val nsd = context.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val main = Handler(Looper.getMainLooper())
    private val worker: ExecutorService = Executors.newCachedThreadPool()
    private val random = SecureRandom()
    private var server: ServerSocket? = null
    private var registration: NsdManager.RegistrationListener? = null
    private var discovery: NsdManager.DiscoveryListener? = null
    private val peers = linkedMapOf<String, NearbyFlowdayDevice>()

    fun startHosting(
        payload: String,
        onCode: (String) -> Unit,
        onRemotePayload: (String) -> Unit,
        onStatus: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        stopAll()
        val pairingCode = "%08d".format(random.nextInt(100_000_000))
        val socket = runCatching { ServerSocket(0) }.getOrElse {
            onError("Could not open a local connection on this phone.")
            return
        }
        server = socket
        onCode(pairingCode)
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                post { onStatus("Ready — keep this screen open and enter the code on the other phone.") }
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                post { onError("This phone could not advertise Flowday on the local Wi-Fi.") }
            }

            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        registration = listener
        val service = NsdServiceInfo().apply {
            serviceName = "Flowday-${Build.MODEL.take(18)}-${UUID.randomUUID().toString().take(4)}"
            serviceType = SERVICE_TYPE
            port = socket.localPort
        }
        runCatching { nsd.registerService(service, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure {
                stopHosting()
                onError("Local discovery is unavailable. Check Wi-Fi and Nearby devices access.")
                return
            }

        worker.execute {
            try {
                socket.accept().use { peer ->
                    peer.soTimeout = SOCKET_TIMEOUT_MS
                    post { onStatus("Phone found — verifying the private pairing code…") }
                    val remote = exchangeAsHost(peer, pairingCode, payload)
                    post {
                        onRemotePayload(remote)
                        onStatus("Sync complete — both plans were merged directly over local Wi-Fi.")
                    }
                }
            } catch (error: Exception) {
                if (!socket.isClosed) post { onError("Pairing failed. Check the code and keep both phones on the same Wi-Fi.") }
            } finally {
                stopHosting()
            }
        }
    }

    fun discover(
        onPeers: (List<NearbyFlowdayDevice>) -> Unit,
        onStatus: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        stopAll()
        peers.clear()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {
                post { onStatus("Looking for a Flowday phone on this Wi-Fi…") }
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (serviceInfo.serviceType != SERVICE_TYPE) return
                @Suppress("DEPRECATION")
                nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit

                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        val host = resolved.host ?: return
                        val device = NearbyFlowdayDevice(
                            id = resolved.serviceName,
                            name = resolved.serviceName.substringBeforeLast("-").replaceFirst("Flowday-", ""),
                            host = host,
                            port = resolved.port,
                        )
                        peers[device.id] = device
                        post {
                            onPeers(peers.values.toList())
                            onStatus("Nearby phone found. Enter the code shown on it.")
                        }
                    }
                })
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                peers.remove(serviceInfo.serviceName)
                post { onPeers(peers.values.toList()) }
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                post { onError("Could not scan the local network. Check Wi-Fi and Nearby devices access.") }
                stopDiscovery()
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        discovery = listener
        runCatching { nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure { onError("Local discovery could not start on this phone.") }
    }

    fun connect(
        device: NearbyFlowdayDevice,
        pairingCode: String,
        payload: String,
        onRemotePayload: (String) -> Unit,
        onStatus: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        stopDiscovery()
        worker.execute {
            try {
                post { onStatus("Connecting directly to ${device.name}…") }
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(device.host, device.port), CONNECT_TIMEOUT_MS)
                    socket.soTimeout = SOCKET_TIMEOUT_MS
                    val remote = exchangeAsClient(socket, pairingCode, payload)
                    post {
                        onRemotePayload(remote)
                        onStatus("Sync complete — newer task and step edits were merged on this phone.")
                    }
                }
            } catch (error: Exception) {
                post { onError("Could not unlock the peer. Recheck the code and keep both phones on the same Wi-Fi.") }
            }
        }
    }

    fun stopAll() {
        stopDiscovery()
        stopHosting()
    }

    fun close() {
        stopAll()
        worker.shutdownNow()
    }

    private fun stopHosting() {
        runCatching { server?.close() }
        server = null
        registration?.let { listener -> runCatching { nsd.unregisterService(listener) } }
        registration = null
    }

    private fun stopDiscovery() {
        discovery?.let { listener -> runCatching { nsd.stopServiceDiscovery(listener) } }
        discovery = null
    }

    private fun exchangeAsHost(socket: Socket, code: String, payload: String): String {
        val input = DataInputStream(socket.getInputStream().buffered())
        val output = DataOutputStream(socket.getOutputStream().buffered())
        val pair = ephemeralKeyPair()
        val peer = readPublicKey(input)
        writePublicKey(output, pair)
        val key = sessionKey(pair, peer, code)
        val remote = readEncrypted(input, key)
        writeEncrypted(output, key, payload)
        return remote
    }

    private fun exchangeAsClient(socket: Socket, code: String, payload: String): String {
        val input = DataInputStream(socket.getInputStream().buffered())
        val output = DataOutputStream(socket.getOutputStream().buffered())
        val pair = ephemeralKeyPair()
        writePublicKey(output, pair)
        val peer = readPublicKey(input)
        val key = sessionKey(pair, peer, code)
        writeEncrypted(output, key, payload)
        return readEncrypted(input, key)
    }

    private fun ephemeralKeyPair(): KeyPair = KeyPairGenerator.getInstance("EC").run {
        initialize(ECGenParameterSpec("secp256r1"), random)
        generateKeyPair()
    }

    private fun writePublicKey(output: DataOutputStream, pair: KeyPair) {
        output.writeInt(pair.public.encoded.size)
        output.write(pair.public.encoded)
        output.flush()
    }

    private fun readPublicKey(input: DataInputStream): java.security.PublicKey {
        val size = input.readInt()
        require(size in 1..MAX_PUBLIC_KEY_BYTES)
        return KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(input.readExactly(size)))
    }

    private fun sessionKey(pair: KeyPair, peer: java.security.PublicKey, code: String): SecretKey {
        val agreement = KeyAgreement.getInstance("ECDH").apply {
            init(pair.private)
            doPhase(peer, true)
        }
        val secret = agreement.generateSecret()
        val salt = MessageDigest.getInstance("SHA-256").digest(secret + INFO)
        val specification = PBEKeySpec(code.toCharArray(), salt, 210_000, 256)
        val expanded = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(specification).encoded
        specification.clearPassword()
        secret.fill(0)
        return SecretKeySpec(expanded, "AES")
    }

    private fun writeEncrypted(output: DataOutputStream, key: SecretKey, plaintext: String) {
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        }
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        require(encrypted.size <= MAX_PAYLOAD_BYTES)
        output.write(iv)
        output.writeInt(encrypted.size)
        output.write(encrypted)
        output.flush()
    }

    private fun readEncrypted(input: DataInputStream, key: SecretKey): String {
        val iv = input.readExactly(12)
        val size = input.readInt()
        require(size in 1..MAX_PAYLOAD_BYTES)
        val encrypted = input.readExactly(size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        }
        return cipher.doFinal(encrypted).toString(Charsets.UTF_8)
    }

    private fun DataInputStream.readExactly(size: Int) = ByteArray(size).also(::readFully)

    private fun post(block: () -> Unit) {
        main.post { block() }
    }

    private companion object {
        const val SERVICE_TYPE = "_flowday-sync._tcp."
        const val CONNECT_TIMEOUT_MS = 10_000
        const val SOCKET_TIMEOUT_MS = 20_000
        const val MAX_PUBLIC_KEY_BYTES = 4_096
        const val MAX_PAYLOAD_BYTES = 4 * 1024 * 1024
        val INFO = "Flowday local sync v1".toByteArray(Charsets.UTF_8)
    }
}
