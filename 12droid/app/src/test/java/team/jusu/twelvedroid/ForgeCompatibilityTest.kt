package team.jusu.twelvedroid

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ForgeCompatibilityTest {
    private val engine = ForgeEngine(RuntimeEnvironment.getApplication())

    private fun packageFor(abis: Set<String>, minApi: Int = 26) = ForgePackage(
        name = "runtime",
        version = "1.0.0",
        description = "Compatibility fixture",
        downloadUrl = "https://packages.example.test/runtime.zip",
        sha256 = "0".repeat(64),
        supportedAbis = abis,
        minAndroidApi = minApi
    )

    @Test
    fun acceptsMatchingArm64Package() {
        engine.validateCompatibility(packageFor(setOf("arm64-v8a")), listOf("arm64-v8a", "armeabi-v7a"), 31)
    }

    @Test
    fun acceptsArchitectureIndependentPackage() {
        engine.validateCompatibility(packageFor(setOf("any")), listOf("arm64-v8a"), 31)
    }

    @Test
    fun rejectsPackageForDifferentAbi() {
        val error = runCatching {
            engine.validateCompatibility(packageFor(setOf("x86_64")), listOf("arm64-v8a"), 31)
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("does not support this device ABI"))
    }

    @Test
    fun rejectsPackageRequiringNewerAndroidApi() {
        val error = runCatching {
            engine.validateCompatibility(packageFor(setOf("arm64-v8a"), minApi = 33), listOf("arm64-v8a"), 31)
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("requires Android API 33"))
    }

    @Test
    fun rejectsInvalidAbiDeclarations() {
        val error = runCatching {
            engine.validateCompatibility(packageFor(setOf("any", "arm64-v8a")), listOf("arm64-v8a"), 31)
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }
}
