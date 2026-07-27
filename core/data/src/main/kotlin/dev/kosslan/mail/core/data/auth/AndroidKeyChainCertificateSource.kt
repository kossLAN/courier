package dev.kosslan.mail.core.data.auth

import android.content.Context
import android.security.KeyChain
import dev.kosslan.mail.core.jmap.ClientCertificateSource
import java.security.PrivateKey
import java.security.cert.X509Certificate

/**
 * Resolves a user-approved certificate alias from Android KeyChain.
 *
 * Key material stays inside the system-backed credential provider; this class
 * only returns the handles required by JSSE during a TLS handshake.
 */
public class AndroidKeyChainCertificateSource(context: Context) : ClientCertificateSource {
    private val applicationContext: Context = context.applicationContext

    override fun privateKey(alias: String): PrivateKey? =
        KeyChain.getPrivateKey(applicationContext, alias)

    override fun certificateChain(alias: String): Array<X509Certificate>? =
        KeyChain.getCertificateChain(applicationContext, alias)
}
