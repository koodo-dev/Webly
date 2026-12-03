package com.koodo.webly.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignInTabTest {
    @Test fun recognizesGoogleSignInAndOAuthEndpoints() {
        assertTrue(SignInTab.isGoogleSignIn("https://accounts.google.com/o/oauth2/v2/auth?client_id=example"))
        assertTrue(SignInTab.isGoogleSignIn("https://accounts.google.com/signin/oauth"))
        assertTrue(SignInTab.isGoogleSignIn("https://accounts.google.com/v3/signin/identifier"))
        assertTrue(SignInTab.isGoogleSignIn("https://accounts.google.com/ServiceLogin"))
    }

    @Test fun filtersUnrelatedOrUntrustedUrls() {
        assertFalse(SignInTab.isGoogleSignIn("https://accounts.google.com/ManageAccount"))
        assertFalse(SignInTab.isGoogleSignIn("https://accounts.google.com.example.org/o/oauth2/v2/auth"))
        assertFalse(SignInTab.isGoogleSignIn("https://accounts.google.com@evil.example/o/oauth2/v2/auth"))
        assertFalse(SignInTab.isGoogleSignIn("https://example@accounts.google.com/o/oauth2/v2/auth"))
        assertFalse(SignInTab.isGoogleSignIn("https://accounts.google.com:8443/o/oauth2/v2/auth"))
        assertFalse(SignInTab.isGoogleSignIn("http://accounts.google.com/o/oauth2/v2/auth"))
        assertFalse(SignInTab.isGoogleSignIn("invalid uri"))
    }
}
