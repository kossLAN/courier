package dev.kosslan.mail.core.data.session

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.auth.AccountAuthentication
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.auth.CredentialStore
import dev.kosslan.mail.core.data.auth.toCredentialBundle
import dev.kosslan.mail.core.data.auth.toJmapCredentials
import dev.kosslan.mail.core.data.calendar.CalendarRemoteDataSource
import dev.kosslan.mail.core.data.calendar.JmapCalendarRemoteDataSource
import dev.kosslan.mail.core.data.compose.IdentityRemoteDataSource
import dev.kosslan.mail.core.data.compose.JmapIdentityRemoteDataSource
import dev.kosslan.mail.core.data.compose.JmapSubmissionRemoteDataSource
import dev.kosslan.mail.core.data.compose.SubmissionRemoteDataSource
import dev.kosslan.mail.core.data.contact.ContactRemoteDataSource
import dev.kosslan.mail.core.data.contact.JmapContactRemoteDataSource
import dev.kosslan.mail.core.data.files.FileRemoteDataSource
import dev.kosslan.mail.core.data.files.JmapFileRemoteDataSource
import dev.kosslan.mail.core.data.filter.FilterRemoteDataSource
import dev.kosslan.mail.core.data.filter.JmapFilterRemoteDataSource
import dev.kosslan.mail.core.data.mail.JmapMailRemoteDataSource
import dev.kosslan.mail.core.data.mail.MailRemoteDataSource
import dev.kosslan.mail.core.data.mail.mailResult
import dev.kosslan.mail.core.data.push.JmapPushDataSource
import dev.kosslan.mail.core.data.push.PushJmapDataSource
import dev.kosslan.mail.core.data.security.AccountSecurityRemoteDataSource
import dev.kosslan.mail.core.data.security.JmapAccountSecurityRemoteDataSource
import dev.kosslan.mail.core.jmap.AccountSecurityApi
import dev.kosslan.mail.core.jmap.BlobClient
import dev.kosslan.mail.core.jmap.CalendarAdminApi
import dev.kosslan.mail.core.jmap.CalendarApi
import dev.kosslan.mail.core.jmap.CalendarImportApi
import dev.kosslan.mail.core.jmap.ClientCertificateSource
import dev.kosslan.mail.core.jmap.ContactApi
import dev.kosslan.mail.core.jmap.FileApi
import dev.kosslan.mail.core.jmap.JmapCapabilities
import dev.kosslan.mail.core.jmap.JmapClient
import dev.kosslan.mail.core.jmap.JmapSession
import dev.kosslan.mail.core.jmap.MailApi
import dev.kosslan.mail.core.jmap.MailStateApi
import dev.kosslan.mail.core.jmap.MailStateTokens
import dev.kosslan.mail.core.jmap.MtlsOkHttpClientFactory
import dev.kosslan.mail.core.jmap.OAuthTokens
import dev.kosslan.mail.core.jmap.PushApi
import dev.kosslan.mail.core.jmap.SieveApi
import dev.kosslan.mail.core.jmap.StateChange
import kotlinx.coroutines.flow.Flow
import okhttp3.OkHttpClient

internal class JmapSessionClientFactory(
    private val baseHttpClient: OkHttpClient,
    private val certificateSource: ClientCertificateSource,
    private val credentialStore: CredentialStore,
    private val clock: Clock,
) : SessionClientFactory {
    override fun create(credentials: AccountCredentials): SessionClient = JmapSessionClient(
        initialCredentials = credentials,
        httpClient = credentials.httpClient(),
        credentialStore = credentialStore,
        clock = clock,
    )

    private fun AccountCredentials.httpClient(): OkHttpClient =
        clientCertificateAlias?.let { alias ->
            MtlsOkHttpClientFactory(baseHttpClient).create(alias, certificateSource)
        } ?: baseHttpClient
}

private class JmapSessionClient(
    initialCredentials: AccountCredentials,
    httpClient: OkHttpClient,
    private val credentialStore: CredentialStore,
    clock: Clock,
) : SessionClient {
    override var currentCredentials: AccountCredentials = initialCredentials
        private set

    private val jmapClient: JmapClient =
        JmapClient(
            httpClient = httpClient,
            clock = clock,
            onOAuthTokensChanged = ::persistRefreshedTokens,
        )
    private val blobClient = BlobClient(jmapClient)
    private val mailApi = MailApi(jmapClient)
    private val mailStateApi = MailStateApi(jmapClient)

    override val mailRemoteDataSource: MailRemoteDataSource =
        JmapMailRemoteDataSource(
            api = mailApi,
            blobClient = blobClient,
        )

    override fun stateChanges(): Flow<StateChange> = jmapClient.stateChanges()

    override suspend fun mailStateTokens(): AppResult<MailStateTokens> =
        mailResult(mailStateApi::getStateTokens)

    override val pushRemoteDataSource: PushJmapDataSource =
        JmapPushDataSource(PushApi(jmapClient))

    override val submissionRemoteDataSource: SubmissionRemoteDataSource =
        JmapSubmissionRemoteDataSource(
            api = dev.kosslan.mail.core.jmap.SubmissionApi(jmapClient, clock),
            blobClient = blobClient,
        )

    override val identityRemoteDataSource: IdentityRemoteDataSource =
        JmapIdentityRemoteDataSource(dev.kosslan.mail.core.jmap.IdentityApi(jmapClient))

    override val supportsCalendars: Boolean
        get() = jmapClient.hasCapability(JmapCapabilities.CALENDARS)

    override val calendarRemoteDataSource: CalendarRemoteDataSource =
        JmapCalendarRemoteDataSource(
            client = jmapClient,
            api = CalendarApi(jmapClient),
            importApi = CalendarImportApi(jmapClient),
            blobClient = blobClient,
        )

    override val supportsContacts: Boolean
        get() = jmapClient.hasCapability(JmapCapabilities.CONTACTS)

    override val contactRemoteDataSource: ContactRemoteDataSource =
        JmapContactRemoteDataSource(
            client = jmapClient,
            api = ContactApi(jmapClient),
        )

    override val supportsFiles: Boolean
        get() = jmapClient.hasCapability(JmapCapabilities.FILES)

    override val fileRemoteDataSource: FileRemoteDataSource =
        JmapFileRemoteDataSource(FileApi(jmapClient, blobClient))

    override val supportsFilters: Boolean
        get() = jmapClient.hasCapability(JmapCapabilities.SIEVE)

    override val supportsVacation: Boolean
        get() = jmapClient.hasCapability(JmapCapabilities.VACATION_RESPONSE)

    override val filterRemoteDataSource: FilterRemoteDataSource =
        JmapFilterRemoteDataSource(SieveApi(jmapClient, blobClient))

    override val supportsAccountSecurity: Boolean
        get() = jmapClient.hasCapability(JmapCapabilities.STALWART)

    override val accountSecurityRemoteDataSource: AccountSecurityRemoteDataSource =
        JmapAccountSecurityRemoteDataSource(
            api = AccountSecurityApi(jmapClient),
            isPasswordAuthentication =
                currentCredentials.authentication is AccountAuthentication.Password,
            username = currentCredentials.username,
        )

    override suspend fun replacePassword(newPassword: String): AppResult<Unit> {
        if (currentCredentials.authentication !is AccountAuthentication.Password) {
            return AppResult.Failure(
                dev.kosslan.mail.core.common.AppError.Authentication(
                    "Password authentication is unavailable",
                ),
            )
        }
        val replacement =
            currentCredentials.copy(
                authentication = AccountAuthentication.Password(newPassword),
            )
        return when (val persisted = credentialStore.save(replacement)) {
            is AppResult.Failure -> persisted

            is AppResult.Success -> {
                currentCredentials = replacement
                mailResult {
                    jmapClient.connect(replacement.serverUrl, replacement.toJmapCredentials())
                    Unit
                }
            }
        }
    }

    override suspend fun connect(): ConnectedAccount {
        val session =
            jmapClient.connect(
                serverUrl = currentCredentials.serverUrl,
                credentials = currentCredentials.toJmapCredentials(),
            )
        val authenticatedUsername =
            session.username
                ?.takeIf(String::isNotBlank)
                ?: currentCredentials.username
        if (authenticatedUsername != currentCredentials.username) {
            currentCredentials =
                AccountCredentials.create(
                    serverUrl = currentCredentials.serverUrl,
                    username = authenticatedUsername,
                    authentication = currentCredentials.authentication,
                    clientCertificateAlias = currentCredentials.clientCertificateAlias,
                )
        }
        return session.toConnectedAccount(jmapClient.accountId, authenticatedUsername)
    }

    override fun close() {
        jmapClient.disconnect()
    }

    private suspend fun persistRefreshedTokens(tokens: OAuthTokens) {
        currentCredentials =
            currentCredentials.copy(
                authentication = AccountAuthentication.Bearer(tokens.toCredentialBundle()),
            )
        if (credentialStore.save(currentCredentials) is AppResult.Failure) {
            throw CredentialPersistenceException()
        }
    }
}

private fun JmapSession.toConnectedAccount(
    jmapAccountId: String,
    fallbackUsername: String,
): ConnectedAccount {
    val account = accounts[jmapAccountId]
    return ConnectedAccount(
        displayName = account?.name.orEmpty(),
        email = username ?: fallbackUsername,
    )
}
