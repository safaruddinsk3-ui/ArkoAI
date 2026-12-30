package com.arko.assistant.tools

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import java.util.Locale
import kotlin.math.min

data class InstalledAppCandidate(
    val label: String,
    val packageName: String
)

data class AppLaunchResult(
    val launched: Boolean,
    val matchedAppName: String?,
    val packageName: String?,
    val message: String
)

/**
 * Pure Kotlin resolver so app matching logic can be verified in JVM unit tests
 * across English, Banglish, and Bengali app names.
 */
object AppNameResolver {

    private val aliasPackageHints: Map<String, List<String>> = mapOf(
        "facebook" to listOf("com.facebook.katana", "com.facebook.lite"),
        "fb" to listOf("com.facebook.katana", "com.facebook.lite"),
        "ফেসবুক" to listOf("com.facebook.katana", "com.facebook.lite"),
        "tiktok" to listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        "tik tok" to listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        "টিকটক" to listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        "instagram" to listOf("com.instagram.android", "com.instagram.lite"),
        "insta" to listOf("com.instagram.android"),
        "ইনস্টাগ্রাম" to listOf("com.instagram.android"),
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "whats app" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "হোয়াটসঅ্যাপ" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "হোয়াটসঅ্যাপ" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "play store" to listOf("com.android.vending"),
        "google play" to listOf("com.android.vending"),
        "প্লে স্টোর" to listOf("com.android.vending"),
        "settings" to listOf("com.android.settings"),
        "সেটিংস" to listOf("com.android.settings"),
        "maps" to listOf("com.google.android.apps.maps"),
        "google maps" to listOf("com.google.android.apps.maps"),
        "ম্যাপস" to listOf("com.google.android.apps.maps"),
        "গুগল ম্যাপস" to listOf("com.google.android.apps.maps"),
        "youtube" to listOf("com.google.android.youtube"),
        "ইউটিউব" to listOf("com.google.android.youtube"),
        "chrome" to listOf("com.android.chrome"),
        "ক্রোম" to listOf("com.android.chrome"),
        "gmail" to listOf("com.google.android.gm"),
        "জিমেইল" to listOf("com.google.android.gm"),
        "camera" to listOf("com.android.camera", "com.google.android.GoogleCamera"),
        "ক্যামেরা" to listOf("com.android.camera", "com.google.android.GoogleCamera"),
        "gallery" to listOf("com.google.android.apps.photos"),
        "photos" to listOf("com.google.android.apps.photos"),
        "গ্যালারি" to listOf("com.google.android.apps.photos"),
        "ফটো" to listOf("com.google.android.apps.photos"),
        "phone" to listOf("com.google.android.dialer", "com.android.dialer"),
        "dialer" to listOf("com.google.android.dialer", "com.android.dialer"),
        "ফোন" to listOf("com.google.android.dialer", "com.android.dialer"),
        "messages" to listOf("com.google.android.apps.messaging", "com.android.mms"),
        "মেসেজ" to listOf("com.google.android.apps.messaging", "com.android.mms"),
        "calculator" to listOf("com.google.android.calculator", "com.android.calculator2"),
        "ক্যালকুলেটর" to listOf("com.google.android.calculator", "com.android.calculator2"),
        "clock" to listOf("com.google.android.deskclock", "com.android.deskclock"),
        "ঘড়ি" to listOf("com.google.android.deskclock", "com.android.deskclock")
    )

    private val bengaliToEnglishLabelMap: Map<String, String> = mapOf(
        "ফেসবুক" to "facebook",
        "টিকটক" to "tiktok",
        "ইনস্টাগ্রাম" to "instagram",
        "হোয়াটসঅ্যাপ" to "whatsapp",
        "হোয়াটসঅ্যাপ" to "whatsapp",
        "প্লে স্টোর" to "play store",
        "সেটিংস" to "settings",
        "ম্যাপস" to "maps",
        "গুগল ম্যাপস" to "maps",
        "ইউটিউব" to "youtube",
        "ক্রোম" to "chrome",
        "জিমেইল" to "gmail",
        "ক্যামেরা" to "camera",
        "গ্যালারি" to "photos",
        "ফোন" to "phone",
        "মেসেজ" to "messages",
        "ক্যালকুলেটর" to "calculator",
        "ঘড়ি" to "clock"
    )

    fun resolveBestMatch(
        requestedName: String,
        installedApps: List<InstalledAppCandidate>
    ): InstalledAppCandidate? {
        val normalizedQuery = normalize(requestedName)
        if (normalizedQuery.isEmpty() || installedApps.isEmpty()) return null

        // 1. Direct package hint match for well-known apps & Bengali names
        val hintedPackages = aliasPackageHints[requestedName.trim().lowercase(Locale.ROOT)]
            ?: aliasPackageHints[normalizedQuery]
        if (!hintedPackages.isNullOrEmpty()) {
            for (pkg in hintedPackages) {
                installedApps.firstOrNull { it.packageName.equals(pkg, ignoreCase = true) }?.let {
                    return it
                }
            }
        }

        val translatedQuery = bengaliToEnglishLabelMap[requestedName.trim().lowercase(Locale.ROOT)]
            ?: normalizedQuery

        // 2. Exact label match
        installedApps.firstOrNull { normalize(it.label) == translatedQuery }?.let { return it }

        // 3. Prefix or substring match
        val substringMatch = installedApps
            .filter {
                val labelNorm = normalize(it.label)
                labelNorm.contains(translatedQuery) || translatedQuery.contains(labelNorm)
            }
            .minByOrNull { kotlin.math.abs(normalize(it.label).length - translatedQuery.length) }
        if (substringMatch != null) return substringMatch

        // 4. Fuzzy Levenshtein distance match
        var bestCandidate: InstalledAppCandidate? = null
        var bestScore = Double.MAX_VALUE
        for (app in installedApps) {
            val labelNorm = normalize(app.label)
            if (labelNorm.isEmpty()) continue
            val dist = levenshtein(translatedQuery, labelNorm)
            val maxLen = maxOf(translatedQuery.length, labelNorm.length).toDouble()
            val ratio = dist / maxLen
            if (ratio < 0.42 && ratio < bestScore) {
                bestScore = ratio
                bestCandidate = app
            }
        }
        return bestCandidate
    }

    fun isSettingsRequest(requestedName: String): Boolean {
        val q = requestedName.trim().lowercase(Locale.ROOT)
        return q == "settings" || q == "system settings" || q == "সেটিংস" || q == "android settings"
    }

    private fun normalize(value: String): String {
        return value.lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{Nd}]"), "")
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = min(
                    min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                )
            }
        }
        return dp[a.length][b.length]
    }
}

class AppLauncherTool(private val context: Context) {

    fun openApp(appName: String): AppLaunchResult {
        val trimmed = appName.trim()
        if (trimmed.isEmpty()) {
            return AppLaunchResult(
                launched = false,
                matchedAppName = null,
                packageName = null,
                message = "No app name was provided."
            )
        }

        val pm = context.packageManager
        val installedApps = queryLauncherApps(pm)
        val match = AppNameResolver.resolveBestMatch(trimmed, installedApps)

        if (match != null) {
            val launchIntent = pm.getLaunchIntentForPackage(match.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            if (launchIntent != null) {
                return runCatching {
                    context.startActivity(launchIntent)
                    AppLaunchResult(
                        launched = true,
                        matchedAppName = match.label,
                        packageName = match.packageName,
                        message = "Opened ${match.label} (${match.packageName})."
                    )
                }.getOrElse { err ->
                    AppLaunchResult(
                        launched = false,
                        matchedAppName = match.label,
                        packageName = match.packageName,
                        message = "Found ${match.label}, but Android blocked launching it: ${err.message}"
                    )
                }
            }
        }

        if (AppNameResolver.isSettingsRequest(trimmed)) {
            return runCatching {
                val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                AppLaunchResult(
                    launched = true,
                    matchedAppName = "Settings",
                    packageName = "com.android.settings",
                    message = "Opened Android Settings."
                )
            }.getOrElse {
                AppLaunchResult(
                    launched = false,
                    matchedAppName = "Settings",
                    packageName = null,
                    message = "Unable to open Settings: ${it.message}"
                )
            }
        }

        return AppLaunchResult(
            launched = false,
            matchedAppName = null,
            packageName = null,
            message = "Could not find an installed app matching '$trimmed' on this device."
        )
    }

    private fun queryLauncherApps(pm: PackageManager): List<InstalledAppCandidate> {
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                mainIntent,
                PackageManager.ResolveInfoFlags.of(0L)
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        return resolveInfos.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
            InstalledAppCandidate(label = label, packageName = pkg)
        }.distinctBy { it.packageName }
    }
}
