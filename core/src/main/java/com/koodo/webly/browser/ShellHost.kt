package com.koodo.webly.browser

import android.content.Context

/**
 * Connects the shared browser to whichever app hosts it: the Webly manager app, or a
 * standalone app generated for a single site (which has no manager or settings screens).
 */
object ShellHost {
    /** Opens the site editor (Webly only). */
    var openSiteSettings: ((Context, String) -> Unit)? = null

    /** Opens the sites manager (Webly only). */
    var openManager: ((Context) -> Unit)? = null

    /** Set by a generated single-site app: the only site it shows. */
    var standaloneSiteId: String? = null

    val isStandalone: Boolean get() = standaloneSiteId != null
}
