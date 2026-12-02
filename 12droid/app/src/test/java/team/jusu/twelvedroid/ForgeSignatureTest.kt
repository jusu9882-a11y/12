package team.jusu.twelvedroid

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.lang.reflect.InvocationTargetException

@RunWith(RobolectricTestRunner::class)
class ForgeSignatureTest {
    private val engine = ForgeEngine(RuntimeEnvironment.getApplication())

    @Test
    fun acceptsValidEd25519Signature() {
        val index = """{"schema":1,"packages":[]}""".toByteArray()
        val privateKey = org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters(ByteArray(32) { it.toByte() }, 0)
        val signer = org.bouncycastle.crypto.signers.Ed25519Signer()
        signer.init(true, privateKey)
        signer.update(index, 0, index.size)
        val signature = signer.generateSignature()
        val spki = org.bouncycastle.asn1.x509.SubjectPublicKeyInfo(
            org.bouncycastle.asn1.x509.AlgorithmIdentifier(org.bouncycastle.asn1.ASN1ObjectIdentifier("1.3.101.112")),
            privateKey.generatePublicKey().encoded
        )
        val key = android.util.Base64.encodeToString(spki.encoded, android.util.Base64.NO_WRAP)
        invoke("verifyIndexSignature", index, signature, key)
    }

    @Test
    fun rejectsTamperedIndexWithOriginalSignature() {
        val index = """{"schema":1,"packages":[]}""".toByteArray()
        val privateKey = org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters(ByteArray(32) { (it + 1).toByte() }, 0)
        val signer = org.bouncycastle.crypto.signers.Ed25519Signer()
        signer.init(true, privateKey)
        signer.update(index, 0, index.size)
        val signature = signer.generateSignature()
        val spki = org.bouncycastle.asn1.x509.SubjectPublicKeyInfo(
            org.bouncycastle.asn1.x509.AlgorithmIdentifier(org.bouncycastle.asn1.ASN1ObjectIdentifier("1.3.101.112")),
            privateKey.generatePublicKey().encoded
        )
        val key = android.util.Base64.encodeToString(spki.encoded, android.util.Base64.NO_WRAP)
        val tampered = index.copyOf().also { it[it.lastIndex] = '!'.code.toByte() }
        val error = try {
            invoke("verifyIndexSignature", tampered, signature, key)
            null
        } catch (e: InvocationTargetException) {
            e.targetException
        }
        assertTrue(error is IllegalStateException)
    }


    @Test
    fun rejectsNonEd25519PublicKey() {
        val index = """{"schema":1,"packages":[]}""".toByteArray()
        val error = try {
            invoke("verifyIndexSignature", index, ByteArray(64), "not-base64")
            null
        } catch (e: InvocationTargetException) {
            e.targetException
        }
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun rejectsIncorrectSignatureLength() {
        val index = """{"schema":1,"packages":[]}""".toByteArray()
        val privateKey = org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters(ByteArray(32) { it.toByte() }, 0)
        val spki = org.bouncycastle.asn1.x509.SubjectPublicKeyInfo(
            org.bouncycastle.asn1.x509.AlgorithmIdentifier(org.bouncycastle.asn1.ASN1ObjectIdentifier("1.3.101.112")),
            privateKey.generatePublicKey().encoded
        )
        val key = android.util.Base64.encodeToString(spki.encoded, android.util.Base64.NO_WRAP)
        val error = try {
            invoke("verifyIndexSignature", index, ByteArray(63), key)
            null
        } catch (e: InvocationTargetException) {
            e.targetException
        }
        assertTrue(error is IllegalArgumentException)
    }

    private fun invoke(name: String, vararg args: Any?) {
        val method = engine.javaClass.declaredMethods.first { it.name == name && it.parameterTypes.size == args.size }
        method.isAccessible = true
        method.invoke(engine, *args)
    }
}
