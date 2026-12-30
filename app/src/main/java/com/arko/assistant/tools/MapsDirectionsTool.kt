package com.arko.assistant.tools

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

data class MapsDirectionsResult(
    val launched: Boolean,
    val originLabel: String,
    val destinationLabel: String,
    val message: String
)

class MapsDirectionsTool(private val context: Context) {

    companion object {
        private const val TAG = "MapsDirectionsTool"
        private const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"
    }

    fun openDirections(origin: String, destination: String): MapsDirectionsResult {
        val cleanDest = destination.trim()
        if (cleanDest.isEmpty()) {
            return MapsDirectionsResult(
                launched = false,
                originLabel = origin,
                destinationLabel = destination,
                message = "Destination cannot be empty."
            )
        }

        val cleanOrigin = origin.trim()
        val isCurrentLocation = cleanOrigin.isEmpty() ||
            cleanOrigin.equals("current location", ignoreCase = true) ||
            cleanOrigin.equals("my location", ignoreCase = true) ||
            cleanOrigin == "আমার অবস্থান" ||
            cleanOrigin == "বর্তমান অবস্থান"

        val uriBuilder = Uri.parse("https://www.google.com/maps/dir/").buildUpon()
            .appendQueryParameter("api", "1")
            .appendQueryParameter("destination", cleanDest)
            .appendQueryParameter("travelmode", "driving")

        if (!isCurrentLocation) {
            uriBuilder.appendQueryParameter("origin", cleanOrigin)
        }

        val mapsUri = uriBuilder.build()
        val mapsIntent = Intent(Intent.ACTION_VIEW, mapsUri).apply {
            setPackage(GOOGLE_MAPS_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val launchedInMaps = runCatching {
            if (mapsIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(mapsIntent)
                true
            } else {
                false
            }
        }.getOrElse {
            Log.w(TAG, "Direct Google Maps package launch failed, trying browser/default handler", it)
            false
        }

        if (launchedInMaps) {
            val originDisplay = if (isCurrentLocation) "your current location" else cleanOrigin
            return MapsDirectionsResult(
                launched = true,
                originLabel = originDisplay,
                destinationLabel = cleanDest,
                message = "Opened Google Maps directions from $originDisplay to $cleanDest."
            )
        }

        val fallbackIntent = Intent(Intent.ACTION_VIEW, mapsUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(fallbackIntent)
            val originDisplay = if (isCurrentLocation) "your current location" else cleanOrigin
            MapsDirectionsResult(
                launched = true,
                originLabel = originDisplay,
                destinationLabel = cleanDest,
                message = "Opened route directions from $originDisplay to $cleanDest."
            )
        }.getOrElse { err ->
            MapsDirectionsResult(
                launched = false,
                originLabel = cleanOrigin,
                destinationLabel = cleanDest,
                message = "Could not open Google Maps directions: ${err.message}"
            )
        }
    }
}
