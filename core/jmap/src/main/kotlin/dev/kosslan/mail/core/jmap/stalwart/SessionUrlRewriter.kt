package dev.kosslan.mail.core.jmap.stalwart

import dev.kosslan.mail.core.jmap.JmapSession

/**
 * Replaces container-internal origins in Stalwart session URLs.
 *
 * Stalwart deployments represented by the RN behavioral reference at commit
 * `802e1e1c` returned origins such as `http://stalwart:8080` even when the
 * client connected through a public reverse proxy. The exact server version
 * was not recorded. String slicing is deliberate: URL parsers may normalize
 * or escape the RFC 6570 braces before blob and event-source substitution.
 */
public object SessionUrlRewriter {
    /** Rewrites absolute URL origins to match [connectedServerUrl]. */
    public fun rewrite(session: JmapSession, connectedServerUrl: String): JmapSession {
        val connectedOrigin = connectedServerUrl.origin() ?: return session
        return session.copy(
            apiUrl = session.apiUrl.withOrigin(connectedOrigin),
            downloadUrl = session.downloadUrl.withOrigin(connectedOrigin),
            uploadUrl = session.uploadUrl.withOrigin(connectedOrigin),
            eventSourceUrl = session.eventSourceUrl.withOrigin(connectedOrigin),
        )
    }

    private fun String.withOrigin(connectedOrigin: String): String {
        val reportedOrigin = origin()
        val alreadyMatches =
            reportedOrigin?.equals(
                connectedOrigin,
                ignoreCase = true,
            ) == true
        return if (reportedOrigin == null || alreadyMatches) {
            this
        } else {
            connectedOrigin + substring(reportedOrigin.length)
        }
    }

    private fun String.origin(): String? = ORIGIN_PATTERN.find(this)?.value

    private val ORIGIN_PATTERN: Regex = Regex("""^https?://[^/?#]+""", RegexOption.IGNORE_CASE)
}
