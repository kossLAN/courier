package dev.kosslan.mail.core.jmap

import java.net.Socket
import java.security.KeyStore
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager
import okhttp3.OkHttpClient

/**
 * Platform-neutral source for a client certificate selected outside this module.
 *
 * Android implementations resolve these values from `KeyChain` so the JMAP
 * transport remains pure JVM and never handles exported private-key bytes.
 */
public interface ClientCertificateSource {
    /** Returns the private key for [alias], or `null` when it is unavailable. */
    public fun privateKey(alias: String): PrivateKey?

    /** Returns the leaf-first certificate chain for [alias], or `null`. */
    public fun certificateChain(alias: String): Array<X509Certificate>?
}

/**
 * Key manager that consistently presents one user-approved certificate alias.
 *
 * The alias is chosen by Android's KeyChain UI before this manager is created,
 * so TLS callbacks must not substitute another identity.
 */
public class ClientCertificateKeyManager(
    private val alias: String,
    private val source: ClientCertificateSource,
) : X509ExtendedKeyManager() {
    override fun getClientAliases(
        keyType: String?,
        issuers: Array<out Principal>?,
    ): Array<String> = arrayOf(alias)

    override fun chooseClientAlias(
        keyType: Array<out String>?,
        issuers: Array<out Principal>?,
        socket: Socket?,
    ): String = alias

    override fun chooseEngineClientAlias(
        keyType: Array<out String>?,
        issuers: Array<out Principal>?,
        engine: SSLEngine?,
    ): String = alias

    override fun getCertificateChain(requestedAlias: String?): Array<X509Certificate>? =
        if (requestedAlias == alias) source.certificateChain(alias) else null

    override fun getPrivateKey(requestedAlias: String?): PrivateKey? =
        if (requestedAlias == alias) source.privateKey(alias) else null

    override fun getServerAliases(
        keyType: String?,
        issuers: Array<out Principal>?,
    ): Array<String>? = null

    override fun chooseServerAlias(
        keyType: String?,
        issuers: Array<out Principal>?,
        socket: Socket?,
    ): String? = null
}

/**
 * Builds an OkHttp transport whose TLS context presents a client certificate.
 *
 * The returned client retains the base client's dispatcher, connection pool,
 * interceptors, timeouts, and other transport policy.
 */
public class MtlsOkHttpClientFactory(private val baseClient: OkHttpClient) {
    /** Creates an isolated client configured for the approved [alias]. */
    public fun create(alias: String, source: ClientCertificateSource): OkHttpClient {
        require(alias.isNotBlank()) { "Client certificate alias must not be blank" }
        val trustManager = systemTrustManager()
        val sslContext =
            SSLContext.getInstance(TLS_PROTOCOL).apply {
                init(
                    arrayOf(ClientCertificateKeyManager(alias, source)),
                    arrayOf(trustManager),
                    null,
                )
            }
        return baseClient
            .newBuilder()
            .sslSocketFactory(sslContext.socketFactory, trustManager)
            .build()
    }
}

private fun systemTrustManager(): X509TrustManager {
    val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
    factory.init(null as KeyStore?)
    return factory.trustManagers
        .filterIsInstance<X509TrustManager>()
        .singleOrNull()
        ?: error("Platform did not provide one X509 trust manager")
}

private const val TLS_PROTOCOL: String = "TLS"
