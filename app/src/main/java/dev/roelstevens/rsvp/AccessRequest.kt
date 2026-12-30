package dev.roelstevens.rsvp

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings

private const val REQUEST_FROM_BUTTON = 2

/** The app's own page in the phone's settings, where Android shows what it restricts for the app. */
fun appInfoPage(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

/** The "Allow access" button of [activity]. */
class AccessRequest(private val activity: Activity) {

    /** Whether Android wanted a reason shown before the request. */
    private var reasonWanted = false

    fun ask() {
        reasonWanted = activity.shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)
        activity.requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), REQUEST_FROM_BUTTON)
    }

    /** Opens the app's page in the phone's settings when Android no longer shows the question. */
    fun answered(requestCode: Int, grantResults: IntArray) {
        // No reason wanted before and after a refusal: Android no longer shows the question. A question
        // closed without an answer looks the same here, and opening the settings page is fine then too
        val notAskedAnymore = requestCode == REQUEST_FROM_BUTTON &&
            grantResults.firstOrNull() == PackageManager.PERMISSION_DENIED &&
            !reasonWanted &&
            !activity.shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)
        if (notAskedAnymore) {
            // A plain start is enough here: the docs ask for startActivityForResult only for the
            // "Unused app settings" switch, which MainActivity opens
            activity.startActivity(appInfoPage(activity))
        }
    }
}
