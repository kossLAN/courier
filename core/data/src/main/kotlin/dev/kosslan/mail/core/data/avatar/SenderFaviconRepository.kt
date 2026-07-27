package dev.kosslan.mail.core.data.avatar

import dev.kosslan.mail.core.data.di.IoDispatcher
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** Loads privacy-filtered business-domain favicons for sender email addresses. */
public fun interface SenderFaviconRepository {
    /**
     * Returns the encoded favicon for [senderEmail], or null when no suitable icon is available.
     *
     * Returned byte arrays must be treated as immutable.
     */
    public suspend fun load(senderEmail: String?): ByteArray?
}

/**
 * Returns the registrable domain used for a sender favicon, excluding personal mail providers.
 *
 * This intentionally mirrors Bulwark webmail's client-side domain rules. It is not a complete
 * public suffix implementation.
 */
public fun senderFaviconDomain(senderEmail: String?): String? {
    val domain =
        senderEmail
            ?.substringAfter('@', missingDelimiterValue = "")
            ?.trim()
            ?.lowercase()
            ?.takeIf { it.isNotEmpty() && DOMAIN_PATTERN.matches(it) }
            ?: return null
    val root = senderFaviconRootDomain(domain)
    return root.takeUnless(PERSONAL_DOMAINS::contains)
}

internal class DuckDuckGoSenderFaviconRepository
@Inject
constructor(
    private val httpClient: OkHttpClient,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val iconBaseUrl: HttpUrl = DUCKDUCKGO_ICON_BASE_URL.toHttpUrl(),
) : SenderFaviconRepository {
    private val iconHttpClient =
        httpClient
            .newBuilder()
            .connectTimeout(ICON_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
            .readTimeout(ICON_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
            .build()
    private val loadedIcons = ConcurrentHashMap<String, ByteArray>()
    private val failedDomains = ConcurrentHashMap.newKeySet<String>()
    private val domainLocks = ConcurrentHashMap<String, Mutex>()

    override suspend fun load(senderEmail: String?): ByteArray? {
        val domain = senderFaviconDomain(senderEmail) ?: return null
        return loadedIcons[domain] ?: if (domain in failedDomains) {
            null
        } else {
            domainLocks.getOrPut(domain, ::Mutex).withLock {
                loadedIcons[domain] ?: if (domain in failedDomains) {
                    null
                } else {
                    val icon = withContext(ioDispatcher) { download(domain) }
                    if (icon == null) {
                        failedDomains += domain
                    } else {
                        loadedIcons[domain] = icon
                    }
                    icon
                }
            }
        }
    }

    private fun download(domain: String): ByteArray? {
        val url = iconBaseUrl.newBuilder().addPathSegment("$domain.ico").build()
        val request = Request.Builder().url(url).get().build()
        return try {
            iconHttpClient.newCall(request).execute().use { response ->
                val body = response.body
                if (
                    !response.isSuccessful ||
                    body.contentLength() > MAX_FAVICON_BYTES
                ) {
                    return null
                }
                body.byteStream().use(::readCapped)
            }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

private fun readCapped(input: java.io.InputStream): ByteArray? {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(ICON_BUFFER_BYTES)
    var count = input.read(buffer)
    while (count >= 0 && output.size() <= MAX_FAVICON_BYTES) {
        output.write(buffer, 0, count)
        count = input.read(buffer)
    }
    return output.toByteArray().takeIf { it.size <= MAX_FAVICON_BYTES }
}

private fun senderFaviconRootDomain(domain: String): String {
    val parts = domain.split('.')
    if (parts.size <= ROOT_DOMAIN_LABEL_COUNT) {
        return domain
    }
    val lastTwo = parts.takeLast(ROOT_DOMAIN_LABEL_COUNT).joinToString(".")
    return if (lastTwo in MULTI_PART_TLDS && parts.size >= MULTI_PART_ROOT_LABEL_COUNT) {
        parts.takeLast(MULTI_PART_ROOT_LABEL_COUNT).joinToString(".")
    } else {
        lastTwo
    }
}

private val DOMAIN_PATTERN = Regex("[a-z0-9](?:[a-z0-9.-]*[a-z0-9])?")
private val MULTI_PART_TLDS =
    setOf(
        "co.uk",
        "org.uk",
        "me.uk",
        "ac.uk",
        "gov.uk",
        "net.uk",
        "co.jp",
        "or.jp",
        "ne.jp",
        "ac.jp",
        "go.jp",
        "co.kr",
        "or.kr",
        "go.kr",
        "ac.kr",
        "co.in",
        "net.in",
        "org.in",
        "ac.in",
        "gov.in",
        "co.nz",
        "org.nz",
        "net.nz",
        "govt.nz",
        "ac.nz",
        "co.za",
        "org.za",
        "net.za",
        "gov.za",
        "ac.za",
        "com.au",
        "net.au",
        "org.au",
        "edu.au",
        "gov.au",
        "com.br",
        "net.br",
        "org.br",
        "edu.br",
        "gov.br",
        "com.cn",
        "net.cn",
        "org.cn",
        "gov.cn",
        "edu.cn",
        "com.mx",
        "net.mx",
        "org.mx",
        "gob.mx",
        "edu.mx",
        "com.ar",
        "net.ar",
        "org.ar",
        "gob.ar",
        "edu.ar",
        "com.tw",
        "net.tw",
        "org.tw",
        "edu.tw",
        "gov.tw",
        "com.hk",
        "net.hk",
        "org.hk",
        "edu.hk",
        "gov.hk",
        "com.sg",
        "net.sg",
        "org.sg",
        "edu.sg",
        "gov.sg",
        "com.my",
        "net.my",
        "org.my",
        "edu.my",
        "gov.my",
        "com.ph",
        "net.ph",
        "org.ph",
        "edu.ph",
        "gov.ph",
        "com.pk",
        "net.pk",
        "org.pk",
        "edu.pk",
        "gov.pk",
        "com.ng",
        "net.ng",
        "org.ng",
        "edu.ng",
        "gov.ng",
        "co.il",
        "org.il",
        "net.il",
        "ac.il",
        "gov.il",
        "co.th",
        "or.th",
        "ac.th",
        "go.th",
        "in.th",
        "co.id",
        "or.id",
        "ac.id",
        "go.id",
        "web.id",
        "com.tr",
        "net.tr",
        "org.tr",
        "edu.tr",
        "gov.tr",
        "com.ua",
        "net.ua",
        "org.ua",
        "edu.ua",
        "gov.ua",
        "com.eg",
        "net.eg",
        "org.eg",
        "edu.eg",
        "gov.eg",
        "com.sa",
        "net.sa",
        "org.sa",
        "edu.sa",
        "gov.sa",
        "co.ke",
        "or.ke",
        "ac.ke",
        "go.ke",
        "ne.ke",
    )
private val PERSONAL_DOMAINS =
    setOf(
        "gmail.com",
        "googlemail.com",
        "outlook.com",
        "hotmail.com",
        "live.com",
        "msn.com",
        "yahoo.com",
        "yahoo.fr",
        "yahoo.co.uk",
        "yahoo.co.jp",
        "aol.com",
        "icloud.com",
        "me.com",
        "mac.com",
        "mail.com",
        "proton.me",
        "protonmail.com",
        "pm.me",
        "tutanota.com",
        "tuta.com",
        "zoho.com",
        "yandex.com",
        "yandex.ru",
        "gmx.com",
        "gmx.net",
        "fastmail.com",
        "hey.com",
        "posteo.de",
        "mailbox.org",
        "example.com",
        "example.org",
    )

private const val DUCKDUCKGO_ICON_BASE_URL = "https://icons.duckduckgo.com/ip3/"
private const val MAX_FAVICON_BYTES = 1024 * 1024
private const val ICON_BUFFER_BYTES = 8 * 1024
private const val ICON_TIMEOUT_MILLIS = 3_000L
private const val ROOT_DOMAIN_LABEL_COUNT = 2
private const val MULTI_PART_ROOT_LABEL_COUNT = 3
