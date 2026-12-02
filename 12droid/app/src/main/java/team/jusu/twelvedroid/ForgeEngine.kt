package team.jusu.twelvedroid

import android.content.Context
import android.os.Build
import android.util.Base64
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.util.Locale
import java.util.zip.ZipInputStream

data class ForgePackage(
    val name: String,
    val version: String,
    val description: String,
    val downloadUrl: String,
    val sha256: String,
    val executablePaths: List<String> = emptyList(),
    val supportedAbis: Set<String> = setOf("any"),
    val minAndroidApi: Int = 26
)

data class ForgeInstalledPackage(
    val name: String,
    val version: String,
    val installDirectory: File
)

/**
 * 12Forge's first package engine.
 *
 * Repository index format:
 * {"schema":1,"packages":[{"name":"...","version":"...","description":"...",
 * "url":"packages/example.zip","sha256":"64 lowercase hex characters",
 * "abis":["arm64-v8a"],"min_android_api":26}]}
 *
 * Package archives are ZIP files. All extraction is staged, checksum-verified,
 * size-limited, and path-checked before the active installation is replaced.
 */
class ForgeEngine(context: Context) {
    private val root = File(context.filesDir, "12forge").apply { mkdirs() }
    private val packagesDir = File(root, "packages").apply { mkdirs() }
    private val stagingDir = File(root, "staging").apply { mkdirs() }

    fun fetchCatalogue(repositoryUrl: String, trustedPublicKey: String): List<ForgePackage> {
        val indexUrl = requireHttps(repositoryUrl.trim())
        val indexBytes = fetchHttpsBytes(indexUrl, MAX_INDEX_BYTES)
        val signatureUrl = "$indexUrl.sig"
        val signatureBytes = fetchHttpsBytes(signatureUrl, MAX_SIGNATURE_BYTES)
        verifyIndexSignature(indexBytes, signatureBytes, trustedPublicKey)

        val json = JSONObject(indexBytes.toString(Charsets.UTF_8))
        require(json.optInt("schema", -1) == 1) { "Unsupported 12Forge repository schema." }
        val array = json.getJSONArray("packages")
        val base = URL(indexUrl)
        return (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            val name = item.getString("name")
            val version = item.getString("version")
            require(NAME.matches(name)) { "Invalid package name: $name" }
            require(VERSION.matches(version)) { "Invalid version for $name" }
            val relative = item.getString("url")
            val resolved = URL(base, relative).toString()
            val packageUrl = URL(resolved)
            require(packageUrl.protocol.equals("https", true) &&
                packageUrl.host.equals(base.host, true) &&
                packageUrl.port == base.port &&
                packageUrl.userInfo == null) {
                "Package downloads must use HTTPS from the same repository host."
            }
            val checksum = item.getString("sha256").lowercase(Locale.ROOT)
            require(SHA256.matches(checksum)) { "Invalid SHA-256 for $name." }
            val executables = item.optJSONArray("executables")
                ?.let { paths -> (0 until paths.length()).map { paths.getString(it) } }
                ?: emptyList()
            executables.forEach { validateRelativePath(it) }
            val abis = item.optJSONArray("abis")?.let { values ->
                (0 until values.length()).map { values.getString(it) }.toSet()
            } ?: setOf("any")
            require(abis.isNotEmpty() && abis.all { it == "any" || ABI.matches(it) }) {
                "Invalid Android ABI declaration for $name."
            }
            require("any" !in abis || abis.size == 1) { "The any ABI cannot be combined with specific ABIs for $name." }
            val minApi = item.optInt("min_android_api", 26)
            require(minApi in 26..100) { "Invalid minimum Android API for $name." }
            ForgePackage(name, version, item.optString("description"), resolved, checksum, executables, abis, minApi)
        }.also { list ->
            require(list.map { it.name }.distinct().size == list.size) { "Repository contains duplicate package names." }
        }
    }

    private fun verifyIndexSignature(indexBytes: ByteArray, signatureBytes: ByteArray, trustedPublicKey: String) {
        val encodedKey = try {
            Base64.decode(trustedPublicKey.trim(), Base64.DEFAULT)
        } catch (_: IllegalArgumentException) {
            throw IllegalArgumentException("Trusted repository public key is not valid Base64.")
        }
        val publicKeyInfo = try {
            SubjectPublicKeyInfo.getInstance(encodedKey)
        } catch (_: Exception) {
            throw IllegalArgumentException("Trusted repository key must be an Ed25519 X.509 public key.")
        }
        require(publicKeyInfo.algorithm.algorithm == org.bouncycastle.asn1.ASN1ObjectIdentifier(ED25519_OID)) {
            "Trusted repository key must use the Ed25519 algorithm."
        }
        val rawKey = publicKeyInfo.publicKeyData.bytes
        require(rawKey.size == ED25519_PUBLIC_KEY_BYTES) { "Invalid Ed25519 public key length." }
        require(signatureBytes.size == ED25519_SIGNATURE_BYTES) { "Repository signature must be a 64-byte Ed25519 signature." }
        val verifier = Ed25519Signer()
        verifier.init(false, Ed25519PublicKeyParameters(rawKey, 0))
        verifier.update(indexBytes, 0, indexBytes.size)
        check(verifier.verifySignature(signatureBytes)) {
            "Repository signature verification failed. The index was rejected."
        }
    }

    private fun fetchHttpsBytes(address: String, limit: Int): ByteArray {
        val parsed = URL(address)
        require(parsed.protocol.equals("https", true) && parsed.userInfo == null) {
            "12Forge repository resources must use HTTPS without embedded credentials."
        }
        val connection = (parsed.openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 20_000
            requestMethod = "GET"
            instanceFollowRedirects = false
        }
        try {
            check(connection.responseCode in 200..299) {
                "Repository resource returned HTTP ${connection.responseCode}"
            }
            return connection.inputStream.use { it.readBytesLimited(limit) }
        } finally {
            connection.disconnect()
        }
    }

    fun installedPackages(): List<ForgeInstalledPackage> =
        packagesDir.listFiles()?.filter { it.isDirectory }?.mapNotNull { directory ->
            val metadata = File(directory, ".12forge-package.json")
            if (!metadata.isFile) null else runCatching {
                val json = JSONObject(metadata.readText())
                ForgeInstalledPackage(json.getString("name"), json.getString("version"), directory)
            }.getOrNull()
        }?.sortedBy { it.name } ?: emptyList()

    fun install(pkg: ForgePackage): ForgeInstalledPackage {
        validateCompatibility(pkg, Build.SUPPORTED_ABIS.toList(), Build.VERSION.SDK_INT)
        require(NAME.matches(pkg.name)) { "Invalid package name." }
        require(VERSION.matches(pkg.version)) { "Invalid package version." }
        require(SHA256.matches(pkg.sha256)) { "Invalid package checksum." }
        require(URL(pkg.downloadUrl).protocol.equals("https", true)) { "Package downloads must use HTTPS." }

        val token = "${pkg.name}-${System.nanoTime()}"
        val archive = File(stagingDir, "$token.zip")
        val extracted = File(stagingDir, "$token.new")
        val target = File(packagesDir, pkg.name)
        val backup = File(stagingDir, "$token.old")
        try {
            download(pkg.downloadUrl, archive)
            check(sha256(archive) == pkg.sha256.lowercase(Locale.ROOT)) {
                "Checksum verification failed for ${pkg.name}; package was not installed."
            }
            extracted.mkdirs()
            extractSafely(archive, extracted)
            pkg.executablePaths.forEach { relative ->
                validateRelativePath(relative)
                val executable = File(extracted, relative)
                check(executable.canonicalPath.startsWith(extracted.canonicalPath + File.separator) &&
                    executable.isFile) { "Declared executable is missing or outside the package: $relative" }
                check(executable.setExecutable(true, false)) {
                    "Could not mark package executable: $relative"
                }
            }
            File(extracted, ".12forge-package.json").writeText(
                JSONObject()
                    .put("name", pkg.name)
                    .put("version", pkg.version)
                    .put("abis", org.json.JSONArray(pkg.supportedAbis.sorted()))
                    .put("min_android_api", pkg.minAndroidApi)
                    .put("executables", org.json.JSONArray(pkg.executablePaths))
                    .toString()
            )
            if (target.exists()) {
                check(target.renameTo(backup)) { "Could not move the previous installation safely." }
            }
            if (!extracted.renameTo(target)) {
                if (backup.exists()) backup.renameTo(target)
                error("Could not activate the new package installation.")
            }
            backup.deleteRecursively()
            return ForgeInstalledPackage(pkg.name, pkg.version, target)
        } finally {
            archive.delete()
            extracted.deleteRecursively()
            if (backup.exists() && !target.exists()) backup.renameTo(target)
        }
    }

    internal fun validateCompatibility(
        pkg: ForgePackage,
        deviceAbis: List<String>,
        androidApi: Int
    ) {
        require(pkg.minAndroidApi in 26..100) { "Invalid minimum Android API for ${pkg.name}." }
        require(pkg.supportedAbis.isNotEmpty() &&
            pkg.supportedAbis.all { it == "any" || ABI.matches(it) } &&
            ("any" !in pkg.supportedAbis || pkg.supportedAbis.size == 1)) {
            "Invalid Android ABI declaration for ${pkg.name}."
        }
        require(androidApi >= pkg.minAndroidApi) {
            "${pkg.name} requires Android API ${pkg.minAndroidApi}; this device provides API $androidApi."
        }
        require("any" in pkg.supportedAbis || deviceAbis.any { it in pkg.supportedAbis }) {
            "${pkg.name} does not support this device ABI. Package supports: ${pkg.supportedAbis.sorted().joinToString()}; device supports: ${deviceAbis.joinToString()}."
        }
    }

    fun executableSearchPath(): String {
        val paths = linkedSetOf<String>()
        installedPackages().forEach { installed ->
            val metadata = JSONObject(File(installed.installDirectory, ".12forge-package.json").readText())
            val executables = metadata.optJSONArray("executables") ?: return@forEach
            for (i in 0 until executables.length()) {
                val relative = executables.getString(i)
                validateRelativePath(relative)
                val file = File(installed.installDirectory, relative)
                if (file.isFile && file.canExecute()) {
                    paths += (file.parentFile ?: installed.installDirectory).absolutePath
                }
            }
        }
        return (paths + listOf("/system/bin", "/system/xbin")).joinToString(":")
    }

    private fun validateRelativePath(path: String) {
        val normalized = path.replace(Char(92), '/')
        require(normalized.isNotBlank() && !normalized.startsWith("/") &&
            !normalized.split('/').any { it.isBlank() || it == "." || it == ".." }) {
            "Unsafe executable path: $path"
        }
    }

    fun remove(packageName: String) {
        require(NAME.matches(packageName)) { "Invalid package name." }
        val target = File(packagesDir, packageName)
        if (target.exists()) {
            require(target.canonicalFile.parentFile == packagesDir.canonicalFile) { "Invalid package path." }
            check(target.deleteRecursively()) { "Could not remove $packageName." }
        }
    }

    private fun download(address: String, destination: File) {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            requestMethod = "GET"
            instanceFollowRedirects = false
        }
        try {
            check(connection.responseCode in 200..299) { "Package server returned HTTP ${connection.responseCode}; redirects are not accepted." }
            connection.inputStream.use { input ->
                FileOutputStream(destination).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        check(total <= MAX_ARCHIVE_BYTES) { "Package archive exceeds the 512 MiB limit." }
                        output.write(buffer, 0, count)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun extractSafely(archive: File, destination: File) {
        var entries = 0
        var totalBytes = 0L
        ZipInputStream(BufferedInputStream(archive.inputStream())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries++
                check(entries <= MAX_ENTRIES) { "Package contains too many archive entries." }
                val relative = entry.name.replace(Char(92), '/').removeSuffix("/")
                check(relative.isNotBlank() && !relative.startsWith("/") &&
                    !relative.split('/').any { it == ".." || it.isEmpty() }) {
                    "Unsafe archive path rejected: ${entry.name}"
                }
                val output = File(destination, relative)
                check(output.canonicalPath.startsWith(destination.canonicalPath + File.separator)) {
                    "Archive path escapes the installation directory."
                }
                if (entry.isDirectory) {
                    output.mkdirs()
                } else {
                    output.parentFile?.mkdirs()
                    FileOutputStream(output).use { stream ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            totalBytes += count
                            check(totalBytes <= MAX_EXTRACTED_BYTES) { "Expanded package exceeds the 1 GiB limit." }
                            stream.write(buffer, 0, count)
                        }
                    }
                }
                zip.closeEntry()
            }
        }
    }

    private fun requireHttps(address: String): String {
        val parsed = URL(address)
        require(parsed.protocol.equals("https", true) && parsed.userInfo == null &&
            parsed.query == null && parsed.ref == null) {
            "12Forge repository URLs must use HTTPS without credentials, query strings, or fragments."
        }
        return parsed.toString()
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun java.io.InputStream.readBytesLimited(limit: Int): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            total += count
            require(total <= limit) { "Repository index is too large." }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    companion object {
        private val NAME = Regex("[a-z0-9][a-z0-9._+-]{0,63}")
        private val VERSION = Regex("[A-Za-z0-9][A-Za-z0-9.+_-]{0,63}")
        private val SHA256 = Regex("[a-f0-9]{64}")
        private val ABI = Regex("(armeabi-v7a|arm64-v8a|x86|x86_64|riscv64)")
        private const val MAX_INDEX_BYTES = 2 * 1024 * 1024
        private const val MAX_SIGNATURE_BYTES = 128
        private const val ED25519_OID = "1.3.101.112"
        private const val ED25519_PUBLIC_KEY_BYTES = 32
        private const val ED25519_SIGNATURE_BYTES = 64
        private const val MAX_ARCHIVE_BYTES = 512L * 1024 * 1024
        private const val MAX_EXTRACTED_BYTES = 1024L * 1024 * 1024
        private const val MAX_ENTRIES = 10_000
    }
}
