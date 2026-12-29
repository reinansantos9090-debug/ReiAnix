package com.reianix.reianix_local.ui.privacy

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.reianix.reianix_local.R

/**
 * Consentimento de primeiro uso do Rei online e
 * religar nas configuracoes: mesmo texto da
 * politica, corrida para varios provedores.
 */
@Composable
internal fun ReiOnlineConsentDialog(
    onAuthorized: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    R.string.rei_online_consent_title,
                ),
            )
        },
        text = {
            Text(
                stringResource(
                    R.string.rei_online_consent_body,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = onAuthorized) {
                Text(stringResource(R.string.more_authorize))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    stringResource(
                        R.string.more_deny_authorize,
                    ),
                )
            }
        },
    )
}
