package com.koodo.webly.browser

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import java.net.URI

internal object SignInTab {
    fun isGoogleSignIn(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true) ||
            !uri.host.equals("accounts.google.com", ignoreCase = true) ||
            uri.rawUserInfo != null || (uri.port != -1 && uri.port != 443)
        ) return false

        val path = uri.path.orEmpty()
        return path.startsWith("/o/oauth2/") ||
            path == "/signin/oauth" || path.startsWith("/signin/oauth/") ||
            path.startsWith("/v3/signin/") || path.startsWith("/signin/v2/") ||
            path == "/ServiceLogin" || path == "/AccountChooser"
    }

    fun launch(context: Context, home: Uri): Boolean {
        if ((home.scheme != "http" && home.scheme != "https") || home.host.isNullOrBlank() || home.userInfo != null) {
            return false
        }
        val webIntent = Intent(Intent.ACTION_VIEW, home).addCategory(Intent.CATEGORY_BROWSABLE)
        val packages = context.packageManager.queryIntentActivities(webIntent, 0)
            .map { it.activityInfo.packageName }.distinct()
        val provider = CustomTabsClient.getPackageName(context, packages) ?: return false

        val tab = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .setSendToExternalDefaultHandlerEnabled(false)
            .build()
        tab.intent.setPackage(provider)
        return try {
            tab.launchUrl(context, home)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
