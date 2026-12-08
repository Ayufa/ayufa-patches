package app.ayufa.patches.twitch.ads

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.ayufa.patches.twitch.shared.Constants.COMPATIBILITY_TWITCH
import app.ayufa.patches.twitch.shared.TWITCH_SETTINGS_CLASS
import app.ayufa.patches.twitch.shared.finishIfEnabledAfterSuperOnCreate
import app.ayufa.patches.twitch.shared.returnVoidIfEnabledCounting
import app.ayufa.patches.twitch.shared.rewriteAllReturnObjects
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction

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

        // Client-side pre-roll / VOD ad properties: force prerolls disabled & VOD ads off when hideAds is enabled.
        AdPropertiesInitFingerprint.method.apply {
            val insns = implementation?.instructions
                ?: throw PatchException("AdProperties.<init> has no implementation")
            val returnIndex = insns.indexOfFirst { it.opcode == Opcode.RETURN_VOID }
            if (returnIndex < 0) {
                throw PatchException("No return-void found in AdProperties.<init>")
            }
            addInstructions(
                returnIndex,
                """
                    invoke-static { p0 }, $TWITCH_SETTINGS_CLASS->sanitizeAdProperties(Ljava/lang/Object;)V
                """.trimIndent()
            )
        }

        // UserAdProperties.getPrerollsDisabled() has regs=1, ins=1 (v0 == this), so rewrite at RETURN after iget-boolean.
        UserAdPropertiesGetPrerollsDisabledFingerprint.method.apply {
            val insns = implementation?.instructions
                ?: throw PatchException("UserAdProperties.getPrerollsDisabled has no implementation")
            val returnIndex = insns.indexOfFirst { it.opcode == Opcode.RETURN }
            if (returnIndex < 0) {
                throw PatchException("No return found in UserAdProperties.getPrerollsDisabled")
            }
            val retReg = (insns[returnIndex] as OneRegisterInstruction).registerA
            addInstructions(
                returnIndex,
                """
                    invoke-static { v$retReg }, $TWITCH_SETTINGS_CLASS->filterPrerollsDisabled(Z)Z
                    move-result v$retReg
                """.trimIndent()
            )
        }

        // Bundle "shouldShowAds" helper (regs=3, ins=1, v0 free scratch).
        ShouldShowAdsBundleFingerprint.method.addInstructions(
            0,
            """
                invoke-static {}, $TWITCH_SETTINGS_CLASS->hideAds()Z
                move-result v0
                if-eqz v0, :ayufa_should_show_ads_stock
                invoke-static {}, $TWITCH_SETTINGS_CLASS->countShouldShowAdsBlocked()V
                const/4 v0, 0x0
                return v0
                :ayufa_should_show_ads_stock
                nop
            """.trimIndent()
        )
    }
}
