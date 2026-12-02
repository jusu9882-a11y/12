package team.jusu.twelvedroid

import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Signature

/**
 * Minimal ADB host transport over Android USB host APIs.
 * The target device must expose the standard ADB USB interface and authorize this app's key.
 */
class AdbUsbClient(private val usbManager: UsbManager) {
    data class InterfaceCandidate(
        val usbInterface: UsbInterface,
        val input: UsbEndpoint,
        val output: UsbEndpoint
    )

    fun findAdbInterface(device: UsbDevice): InterfaceCandidate? {
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            if (intf.interfaceClass != 0xff ||
                intf.interfaceSubclass != 0x42 ||
                intf.interfaceProtocol != 0x01
            ) continue
            var input: UsbEndpoint? = null
            var output: UsbEndpoint? = null
            for (j in 0 until intf.endpointCount) {
                val endpoint = intf.getEndpoint(j)
                if (endpoint.type != android.hardware.usb.UsbConstants.USB_ENDPOINT_XFER_BULK) continue
                if (endpoint.direction == android.hardware.usb.UsbConstants.USB_DIR_IN) input = endpoint
                if (endpoint.direction == android.hardware.usb.UsbConstants.USB_DIR_OUT) output = endpoint
            }
            if (input != null && output != null) return InterfaceCandidate(intf, input, output)
        }
        return null
    }

    fun executeShell(device: UsbDevice, candidate: InterfaceCandidate, command: String): String {
        require(command.isNotBlank()) { "Enter an ADB shell command." }
        require(command.length <= 2048) { "ADB command is too long." }
        check(usbManager.hasPermission(device)) { "USB permission has not been granted." }
        val connection = usbManager.openDevice(device) ?: error("Android could not open this USB device.")
        try {
            check(connection.claimInterface(candidate.usbInterface, true)) {
                "Could not claim the ADB USB interface."
            }
            authenticate(connection, candidate)
            return runShellCommand(connection, candidate, command)
        } finally {
            runCatching { connection.releaseInterface(candidate.usbInterface) }
            connection.close()
        }
    }

    private fun authenticate(connection: UsbDeviceConnection, candidate: InterfaceCandidate) {
        sendPacket(connection, candidate.output, CNXN, 0x01000001, 4096, "host::features=shell_v2,cmd,stat_v2,ls_v2\u0000".toByteArray())
        var signed = false
        var publicKeySent = false
        repeat(8) {
            val packet = readPacket(connection, candidate.input)
            when (packet.command) {
                CNXN -> return
                AUTH -> {
                    when (packet.arg0) {
                        AUTH_TOKEN -> {
                            if (!signed) {
                                sendPacket(connection, candidate.output, AUTH, AUTH_SIGNATURE, 0, signAdbToken(packet.data))
                                signed = true
                            } else if (!publicKeySent) {
                                val key = (adbPublicKey() + " 12Droid\n").toByteArray(Charsets.US_ASCII)
                                sendPacket(connection, candidate.output, AUTH, AUTH_RSAPUBLICKEY, 0, key)
                                publicKeySent = true
                            } else {
                                error("ADB target rejected the 12Droid key. Unlock the target and accept its USB debugging authorization prompt.")
                            }
                        }
                        else -> error("Unsupported ADB authentication request: ${packet.arg0}")
                    }
                }
                else -> error("Unexpected ADB handshake packet 0x${packet.command.toString(16)}")
            }
        }
        error("ADB authentication timed out. Check the target device's USB debugging prompt.")
    }

    private fun runShellCommand(
        connection: UsbDeviceConnection,
        candidate: InterfaceCandidate,
        command: String
    ): String {
        val localId = 1
        sendPacket(
            connection, candidate.output, OPEN, localId, 0,
            ("shell:" + command + "\u0000").toByteArray(Charsets.UTF_8)
        )
        var remoteId = 0
        val output = ByteArrayOutput()
        var opened = false
        repeat(256) {
            val packet = readPacket(connection, candidate.input)
            when (packet.command) {
                OKAY -> {
                    if (packet.arg1 == localId) {
                        remoteId = packet.arg0
                        opened = true
                    }
                }
                WRTE -> {
                    if (packet.arg1 == localId) {
                        if (packet.data.isNotEmpty()) output.append(packet.data)
                        sendPacket(connection, candidate.output, OKAY, localId, packet.arg0, byteArrayOf())
                    }
                }
                CLSE -> {
                    if (packet.arg1 == localId || !opened) {
                        sendPacket(connection, candidate.output, CLSE, localId, packet.arg0, byteArrayOf())
                        return output.toString(Charsets.UTF_8)
                    }
                }
                else -> error("Unexpected ADB shell packet 0x${packet.command.toString(16)}")
            }
        }
        if (remoteId != 0) sendPacket(connection, candidate.output, CLSE, localId, remoteId, byteArrayOf())
        error("ADB shell did not close within the packet limit.")
    }

    private data class Packet(val command: Int, val arg0: Int, val arg1: Int, val data: ByteArray)

    private fun readPacket(connection: UsbDeviceConnection, endpoint: UsbEndpoint): Packet {
        val header = readFully(connection, endpoint, 24)
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val command = buffer.int
        val arg0 = buffer.int
        val arg1 = buffer.int
        val length = buffer.int
        val checksum = buffer.int
        val magic = buffer.int
        check(magic == (command xor -1)) { "Invalid ADB packet magic." }
        check(length in 0..MAX_PAYLOAD) { "ADB packet length is invalid: $length" }
        val data = if (length == 0) byteArrayOf() else readFully(connection, endpoint, length)
        check(data.sumOf { it.toInt() and 0xff } == checksum) { "ADB packet checksum mismatch." }
        return Packet(command, arg0, arg1, data)
    }

    private fun readFully(connection: UsbDeviceConnection, endpoint: UsbEndpoint, length: Int): ByteArray {
        val result = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val count = connection.bulkTransfer(endpoint, result, offset, length - offset, 5000)
            check(count > 0) { "ADB USB read timed out or disconnected." }
            offset += count
        }
        return result
    }

    private fun sendPacket(
        connection: UsbDeviceConnection,
        endpoint: UsbEndpoint,
        command: Int,
        arg0: Int,
        arg1: Int,
        data: ByteArray
    ) {
        require(data.size <= MAX_PAYLOAD) { "ADB payload exceeds negotiated packet size." }
        val packet = ByteBuffer.allocate(24 + data.size).order(ByteOrder.LITTLE_ENDIAN)
        packet.putInt(command)
        packet.putInt(arg0)
        packet.putInt(arg1)
        packet.putInt(data.size)
        packet.putInt(data.sumOf { it.toInt() and 0xff })
        packet.putInt(command xor -1)
        packet.put(data)
        val bytes = packet.array()
        var offset = 0
        while (offset < bytes.size) {
            val count = connection.bulkTransfer(endpoint, bytes, offset, bytes.size - offset, 5000)
            check(count > 0) { "ADB USB write failed or device disconnected." }
            offset += count
        }
    }

    private fun signAdbToken(token: ByteArray): ByteArray {
        check(token.size == 20) { "ADB supplied an invalid authentication token." }
        val key = loadOrCreateKeyPair().private
        return Signature.getInstance("SHA1withRSA").run {
            initSign(key)
            update(token)
            sign()
        }
    }

    private fun adbPublicKey(): String {
        val publicKey = loadOrCreateKeyPair().public as java.security.interfaces.RSAPublicKey
        val modulus = publicKey.modulus
        require(modulus.bitLength() == 2048) { "ADB currently requires a 2048-bit RSA host key." }
        val n = toLittleEndian(modulus, 256)
        val n0 = BigInteger(1, n.copyOfRange(0, 4).reversedArray())
        val radix = BigInteger.ONE.shiftLeft(32)
        val n0inv = radix.subtract(n0.modInverse(radix)).mod(radix).toLong().toInt()
        val rr = toLittleEndian(BigInteger.ONE.shiftLeft(4096).mod(modulus), 256)
        val exponent = publicKey.publicExponent.toInt()
        val blob = ByteBuffer.allocate(4 + 4 + 256 + 256 + 4).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(64)
            .putInt(n0inv)
            .put(n)
            .put(rr)
            .putInt(exponent)
            .array()
        return Base64.encodeToString(blob, Base64.NO_WRAP)
    }

    private fun toLittleEndian(value: BigInteger, size: Int): ByteArray {
        val big = value.toByteArray().let { if (it.size > size && it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it }
        require(big.size <= size)
        return ByteArray(size).also { out ->
            for (i in big.indices) out[i] = big[big.lastIndex - i]
        }
    }

    private fun loadOrCreateKeyPair(): java.security.KeyPair {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "12droid.adb.host"
        val existing = store.getEntry(alias, null) as? KeyStore.PrivateKeyEntry
        if (existing != null) return java.security.KeyPair(existing.certificate.publicKey, existing.privateKey)
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore")
        generator.initialize(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_SIGN
            )
                .setKeySize(2048)
                .setDigests(KeyProperties.DIGEST_SHA1)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .build()
        )
        return generator.generateKeyPair()
    }

    private class ByteArrayOutput {
        private val bytes = java.io.ByteArrayOutputStream()
        fun append(value: ByteArray) {
            require(bytes.size() + value.size <= MAX_SHELL_OUTPUT) { "ADB shell output exceeded 1 MiB." }
            bytes.write(value)
        }
        fun toString(charset: java.nio.charset.Charset): String = bytes.toString(charset.name())
    }

    companion object {
        private const val MAX_PAYLOAD = 1024 * 1024
        private const val MAX_SHELL_OUTPUT = 1024 * 1024
        private const val CNXN = 0x4e584e43
        private const val AUTH = 0x48545541
        private const val OPEN = 0x4e45504f
        private const val OKAY = 0x59414b4f
        private const val WRTE = 0x45545257
        private const val CLSE = 0x45534c43
        private const val AUTH_TOKEN = 1
        private const val AUTH_SIGNATURE = 2
        private const val AUTH_RSAPUBLICKEY = 3
    }
}
