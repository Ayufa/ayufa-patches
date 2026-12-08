package app.ayufa.patches.twitch.ads

import app.morphe.patcher.patch.bytecodePatch
import app.ayufa.patches.twitch.shared.Constants.COMPATIBILITY_TWITCH
import app.ayufa.patches.twitch.shared.TWITCH_SETTINGS_CLASS
import app.ayufa.patches.twitch.shared.finishIfEnabledAfterSuperOnCreate
import app.ayufa.patches.twitch.shared.returnVoidIfEnabledCounting
import app.ayufa.patches.twitch.shared.rewriteAllReturnObjects

@Suppress("unused")
val hideTwitchAdsPatch = bytecodePatch(
    name = "画面内・フィード広告を非表示",
    description = "Twitch のディスカバリーフィード動画広告、ホーム／ブラウズのディスプレイ広告、" +
        "展開型広告、および音声広告をブロックします。有効・無効はアプリ内設定（Ayufaパッチ設定）で切り替えられます。",
    default = true
) {
    compatibleWith(COMPATIBILITY_TWITCH)

    extendWith("extensions/twitch.mpe")

    execute {
        VideoAdPlayerParseAndBuildFingerprint.method.returnVoidIfEnabledCounting(
            "hideAds",
            "countVideoAdParse",
            "ayufa_twitch_video_ad_parse"
        )
        VideoAdPlayerBuildPlayerFingerprint.method.returnVoidIfEnabledCounting(
            "hideAds",
            "countVideoAdBuild",
            "ayufa_twitch_video_ad_build"
        )
        VideoAdPlayerApplyActiveFingerprint.method.returnVoidIfEnabledCounting(
            "hideAds",
            "countVideoAdActive",
            "ayufa_twitch_video_ad_active"
        )

        ExpandableAdsActivityOnCreateFingerprint.method.finishIfEnabledAfterSuperOnCreate(
            "hideAds",
            "ayufa_twitch_expandable_ad"
        )

        val filterString: (String) -> String = { reg ->
            """
                invoke-static { $reg }, $TWITCH_SETTINGS_CLASS->filterAdString(Ljava/lang/String;)Ljava/lang/String;
                move-result-object $reg
            """.trimIndent()
        }
        DisplayAdGetHtmlContentFingerprint.method.rewriteAllReturnObjects(filterString)
        DisplayAdGetImpressionUrlFingerprint.method.rewriteAllReturnObjects(filterString)
        BrowseDisplayAdGetCreativeHtmlFingerprint.method.rewriteAllReturnObjects(filterString)
        BrowseDisplayAdGetImpressionUrlFingerprint.method.rewriteAllReturnObjects(filterString)

        AudioAdsPodGetAudioAdsFingerprint.method.rewriteAllReturnObjects { reg ->
            """
                invoke-static { $reg }, $TWITCH_SETTINGS_CLASS->filterAdList(Ljava/util/List;)Ljava/util/List;
                move-result-object $reg
            """.trimIndent()
        }
    }
}
