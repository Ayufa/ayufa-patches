package app.ayufa.patches.kakaotalk.misc.tracker

import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.returnEarly
import app.ayufa.patches.kakaotalk.misc.tracker.fingerprints.DisableSentryFingerprint
import app.ayufa.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAO
import app.ayufa.patches.shared.misc.privacy.disableSentryTelemetryPatch

@Suppress("unused")
val disableSentryPatch = patch(
    name = "Disable Sentry",
    description = "KakaoTalkのSentryエラーレポートを無効化します。"
) {
    compatibleWith(COMPATIBILITY_KAKAO)
    dependsOn(disableSentryTelemetryPatch)
    execute {
        DisableSentryFingerprint.method.returnEarly()
    }
}