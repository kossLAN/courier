package dev.kosslan.mail.feature.mail

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.kosslan.mail.core.ui.CompactAppHeader

@Composable
internal fun CompactMailHeader(
    title: String,
    @DrawableRes navigationIcon: Int,
    navigationDescription: String,
    onNavigationClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CompactAppHeader(
        title = title,
        navigationIcon = navigationIcon,
        navigationDescription = navigationDescription,
        onNavigationClick = onNavigationClick,
        modifier = modifier,
    )
}
