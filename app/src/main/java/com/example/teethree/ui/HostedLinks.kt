package com.example.teethree.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.net.Uri
import android.provider.Settings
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

/** Android's "Open by default" page for this app, where the person adds the address. */
internal fun openHostedLinkSettings(context: Context) {
    val app = Uri.parse("package:${context.packageName}")
    try {
        context.startActivity(Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, app))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
    }
}
