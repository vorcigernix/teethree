package com.example.teethree.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Card
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.teethree.awareness.HostedAppHost

/**
 * Whether Android hands app.t3.codes links to this app. The site doesn't vouch for Teethree, so
 * nothing opens here until the person allows the address under "Open by default".
 */
internal fun opensHostedLinks(context: Context): Boolean {
    val state =
        runCatching {
                context
                    .getSystemService(DomainVerificationManager::class.java)
                    ?.getDomainVerificationUserState(context.packageName)
            }
            .getOrNull() ?: return false
    return state.isLinkHandlingAllowed &&
        state.hostToStateMap[HostedAppHost] in
            setOf(
                DomainVerificationUserState.DOMAIN_STATE_SELECTED,
                DomainVerificationUserState.DOMAIN_STATE_VERIFIED,
            )
}

@Composable
internal fun HostedLinksCard() {
    val context = LocalContext.current
    var opens by remember { mutableStateOf(opensHostedLinks(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { opens = opensHostedLinks(context) }
    Card(
        onClick = { openLinkSettings(context) },
        modifier = Modifier.fillMaxWidth().testTag("hosted-links"),
    ) {
        ListItem(
            headlineContent = { Text("Open T3 Code links") },
            supportingContent = {
                Text(
                    if (opens) "Thread links from $HostedAppHost open in Teethree."
                    else
                        "Thread links from $HostedAppHost open in your browser. Tap, turn on " +
                            "Open supported links, and add $HostedAppHost."
                )
            },
        )
    }
}

private fun openLinkSettings(context: Context) {
    val app = Uri.parse("package:${context.packageName}")
    try {
        context.startActivity(Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, app))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
    }
}
