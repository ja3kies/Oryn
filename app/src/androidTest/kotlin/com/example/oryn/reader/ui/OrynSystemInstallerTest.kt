package com.example.oryn.reader.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.example.oryn.reader.ui.screen.systemInstallIntent
import org.junit.Assert.*
import org.junit.Test

class OrynSystemInstallerTest {
    @Suppress("DEPRECATION")
    @Test fun verifiedApkUsesASystemInstallComponentWithOneReadGrant() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pm = context.packageManager
        val uri = Uri.parse("content://${context.packageName}.updates/update-preview-test.apk")
        val intent = checkNotNull(systemInstallIntent(pm, uri))
        val installer = checkNotNull(intent.component)
        assertEquals(Intent.ACTION_INSTALL_PACKAGE, intent.action)
        assertEquals(uri, intent.data)
        assertEquals(uri, intent.clipData?.getItemAt(0)?.uri)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.flags)
        assertEquals(PackageManager.PERMISSION_GRANTED, pm.checkPermission(Manifest.permission.INSTALL_PACKAGES, installer.packageName))
        assertTrue(pm.queryIntentActivities(intent, PackageManager.MATCH_SYSTEM_ONLY).any {
            it.activityInfo.packageName == installer.packageName && it.activityInfo.name == installer.className
        })
    }

    @Test(expected = IllegalArgumentException::class)
    fun apkFromAFileUriIsRejectedBeforeResolution() {
        val pm = InstrumentationRegistry.getInstrumentation().targetContext.packageManager
        systemInstallIntent(pm, Uri.parse("file:///Download/oryn.apk"))
    }
}
