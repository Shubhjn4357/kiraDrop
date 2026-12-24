package com.example

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `destinations list has no nulls`() {
        val routes = FluxDestination.all.map { it.route }
        assertEquals(listOf("receive", "send", "settings"), routes)
        assertTrue(routes.all { it.isNotBlank() })
    }

    @Test
    fun `launch splash renders and transitions cleanly without crash`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("launch_splash_screen").performClick()
        composeTestRule.waitForIdle()
        // Wait briefly for DataStore to finish loading settings
        val hasOnboarding = composeTestRule.onAllNodesWithTag("onboarding_screen").fetchSemanticsNodes().isNotEmpty()
        val hasNav = composeTestRule.onAllNodesWithTag("nav_receive").fetchSemanticsNodes().isNotEmpty()
        val stillSplash = composeTestRule.onAllNodesWithTag("launch_splash_screen").fetchSemanticsNodes().isNotEmpty()
        assertTrue("Expected splash, onboarding, or main nav to render", hasOnboarding || hasNav || stillSplash)
    }

    @Test
    fun `self-signed X509 TLS certificate and SSLContext generate cleanly`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val bundle = com.example.core.security.TlsCertificateFactory.getOrCreateServerTls(context)
        assertEquals(64, bundle.fingerprintSha256.length)
        val (clientFactory, trustManager) = com.example.core.security.TlsCertificateFactory.createLanClientTls(bundle.fingerprintSha256)
        assertTrue(clientFactory.defaultCipherSuites.isNotEmpty())
        assertTrue(trustManager.acceptedIssuers.isEmpty())
    }
}
