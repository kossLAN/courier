package dev.kosslan.mail.core.jmap

import java.net.Socket
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import javax.net.ssl.SSLEngine
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ClientCertificateKeyManagerTest {
    private val privateKey =
        object : PrivateKey {
            override fun getAlgorithm(): String = "RSA"

            override fun getFormat(): String = "PKCS#8"

            override fun getEncoded(): ByteArray = byteArrayOf(1, 2, 3)
        }
    private val chain = emptyArray<X509Certificate>()
    private val source =
        object : ClientCertificateSource {
            override fun privateKey(alias: String): PrivateKey? = privateKey

            override fun certificateChain(alias: String): Array<X509Certificate>? = chain
        }
    private val keyManager = ClientCertificateKeyManager("account-certificate", source)

    @Test
    fun `always selects the configured KeyChain alias for client authentication`() {
        assertEquals(
            "account-certificate",
            keyManager.chooseClientAlias(arrayOf("RSA"), emptyArray<Principal>(), null as Socket?),
        )
        assertEquals(
            "account-certificate",
            keyManager.chooseEngineClientAlias(
                arrayOf("RSA"),
                emptyArray<Principal>(),
                null as SSLEngine?,
            ),
        )
        assertArrayEquals(
            arrayOf("account-certificate"),
            keyManager.getClientAliases("RSA", emptyArray()),
        )
    }

    @Test
    fun `only exposes key material for the configured alias`() {
        assertEquals(privateKey, keyManager.getPrivateKey("account-certificate"))
        assertArrayEquals(chain, keyManager.getCertificateChain("account-certificate"))
        assertNull(keyManager.getPrivateKey("other"))
        assertNull(keyManager.getCertificateChain("other"))
        assertNull(keyManager.getServerAliases("RSA", emptyArray()))
        assertNull(keyManager.chooseServerAlias("RSA", emptyArray(), null))
    }

    @Test
    fun `builds an isolated OkHttp transport with the client certificate`() {
        val baseClient = OkHttpClient()

        val mtlsClient =
            MtlsOkHttpClientFactory(baseClient).create(
                alias = "account-certificate",
                source = source,
            )

        assertNotSame(baseClient, mtlsClient)
        assertNotSame(baseClient.sslSocketFactory, mtlsClient.sslSocketFactory)
    }
}
