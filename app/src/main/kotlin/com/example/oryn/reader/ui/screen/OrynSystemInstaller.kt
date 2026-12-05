package com.example.oryn.reader.ui.screen

import android.Manifest
import android.content.ClipData
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

/**
 * Keep the verified APK in Oryn's private cache and grant read access to Android's
 * package installer only, not to the app chosen as the default viewer for APK files.
 */
@Suppress("DEPRECATION")
internal fun systemInstallIntent(packageManager: PackageManager, packageUri: Uri): Intent? {
    require(packageUri.scheme == "content")
    val flags = PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_SYSTEM_ONLY
    val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).setDataAndType(packageUri, APK_MIME_TYPE)
    val systemInstallers = packageManager.queryIntentActivities(intent, flags)
        .mapNotNull { it.activityInfo }
        .filter { it.exported && packageManager.checkPermission(
            Manifest.permission.INSTALL_PACKAGES, it.packageName
        ) == PackageManager.PERMISSION_GRANTED }
        .distinctBy { it.packageName to it.name }
    val installer = systemInstallers.singleOrNull() ?: return null
    return intent.apply {
        component = ComponentName(installer.packageName, installer.name)
        clipData = ClipData.newRawUri("Oryn update", packageUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
