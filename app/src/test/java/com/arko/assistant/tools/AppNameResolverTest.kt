package com.arko.assistant.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppNameResolverTest {

    private val installed = listOf(
        InstalledAppCandidate("Facebook", "com.facebook.katana"),
        InstalledAppCandidate("WhatsApp", "com.whatsapp"),
        InstalledAppCandidate("Instagram", "com.instagram.android"),
        InstalledAppCandidate("TikTok", "com.zhiliaoapp.musically"),
        InstalledAppCandidate("Google Play Store", "com.android.vending"),
        InstalledAppCandidate("Maps", "com.google.android.apps.maps"),
        InstalledAppCandidate("Settings", "com.android.settings")
    )

    @Test
    fun `resolves Bengali and English app names via hints and fuzzy match`() {
        assertEquals("com.facebook.katana", AppNameResolver.resolveBestMatch("ফেসবুক", installed)?.packageName)
        assertEquals("com.whatsapp", AppNameResolver.resolveBestMatch("হোয়াটসঅ্যাপ", installed)?.packageName)
        assertEquals("com.zhiliaoapp.musically", AppNameResolver.resolveBestMatch("টিকটক", installed)?.packageName)
        assertEquals("com.android.vending", AppNameResolver.resolveBestMatch("Play Store", installed)?.packageName)
        assertEquals("com.instagram.android", AppNameResolver.resolveBestMatch("Instgram", installed)?.packageName)
        assertEquals("com.google.android.apps.maps", AppNameResolver.resolveBestMatch("Google Maps", installed)?.packageName)
    }

    @Test
    fun `returns null when no app matches`() {
        assertNull(AppNameResolver.resolveBestMatch("NonExistentAppXYZ", installed))
    }
}
