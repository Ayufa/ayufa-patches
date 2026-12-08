package app.ayufa.patches.twitch.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

internal object Constants {

    /**
     * Twitch for Android (phone build).
     *
     * Targets 32.3.0 (distributed as split APKs / XAPK, which Morphe
     * Manager merges automatically).
     */
    val COMPATIBILITY_TWITCH = Compatibility(
        name = "Twitch",
        packageName = "tv.twitch.android.app",
        apkFileType = ApkFileType.APK_REQUIRED,
        appIconColor = 0x9146FF,
        signatures = setOf(
            // Twitch Interactive signing certificate (SHA-256, APK Sig v2/v3)
            "1338f9b049893cc70b78432a177582f90bd4bc6296ea4ed35bcc7df59687ac53"
        ),
        targets = listOf(
            AppTarget(
                version = "32.3.0",
                minSdk = 26
            )
        )
    )
}
