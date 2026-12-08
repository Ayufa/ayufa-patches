package app.ayufa.patches.twitch.ads

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.stringOption
import app.ayufa.patches.twitch.shared.Constants.COMPATIBILITY_TWITCH
import app.ayufa.patches.twitch.shared.TWITCH_AD_PROXY_CLASS
import app.ayufa.patches.twitch.shared.rewriteAllReturnObjects

private const val LOAD_OPTIONS_CLASS = "Lcom/amazonaws/ivs/player/MediaPlayer\$LoadOptions;"

private fun escapeSmaliString(value: String): String =
    value.replace("\\", "\\\\").replace("\"", "\\\"")

@Suppress("unused")
val streamAdProxyPatch = bytecodePatch(
    name = "ライブ配信の本編広告をブロック",
    description = "ライブ配信の HLS プレイリスト取得先（usher.ttvnw.net）を広告回避プロキシにリダイレクトします。" +
        "標準では eu.luminous.dev を使用し、アプリ内の「Ayufaパッチ設定」からリージョン変更や OFF が可能です。",
    default = true
) {
    compatibleWith(COMPATIBILITY_TWITCH)

    extendWith("extensions/twitch.mpe")

    val proxyUrl by stringOption(
        key = "proxyUrl",
        default = "",
        title = "カスタムプロキシ URL（任意）",
        description = "空欄の場合は組み込みの eu.luminous.dev を使用します（アプリ内「Ayufaパッチ設定」からいつでも変更可能）。" +
            "独自プロキシを使う場合は https://example.com/live/{channel} の形式で指定してください。"
    )

    execute {
        val configuredProxy = proxyUrl?.trim().orEmpty()
        if (configuredProxy.isNotEmpty()) {
            val proxyClass = mutableClassDefByOrNull(TWITCH_AD_PROXY_CLASS)
                ?: throw PatchException("TwitchAdProxy extension class not found")
            val getter = proxyClass.methods.firstOrNull {
                it.name == "getDefaultCustomProxyUrl" && it.returnType == "Ljava/lang/String;"
            } ?: throw PatchException("TwitchAdProxy.getDefaultCustomProxyUrl() not found")

            val escaped = escapeSmaliString(configuredProxy)
            getter.addInstructions(
                0,
                """
                    const-string v0, "$escaped"
                    return-object v0
                """
            )
        }

        CorePlayerLoadOptionsFingerprint.method.addInstructions(
            0,
            """
                invoke-static { p0, p1 }, $TWITCH_AD_PROXY_CLASS->prepareLoadOptions(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
                move-result-object p1
                check-cast p1, $LOAD_OPTIONS_CLASS
            """.trimIndent()
        )

        CorePlayerHandleErrorFingerprint.method.addInstructions(
            0,
            """
                invoke-static { p0, p1, p2, p4 }, $TWITCH_AD_PROXY_CLASS->tryFallbackOnError(Ljava/lang/Object;Ljava/lang/String;ILjava/lang/String;)Z
                move-result v0
                if-eqz v0, :ayufa_no_fallback
                return-void
                :ayufa_no_fallback
                nop
            """.trimIndent()
        )

        CorePlayerPreloadUriFingerprint.method.addInstructions(
            0,
            """
                invoke-static { p1 }, $TWITCH_AD_PROXY_CLASS->rewritePreloadUri(Landroid/net/Uri;)Landroid/net/Uri;
                move-result-object p1
            """.trimIndent()
        )

        CorePlayerLoadSourceFingerprint.method.addInstructions(
            0,
            """
                invoke-static { p1 }, $TWITCH_AD_PROXY_CLASS->noteLoadSource(Ljava/lang/Object;)V
            """.trimIndent()
        )

        CorePlayerLoadSourceWithConfigFingerprint.method.addInstructions(
            0,
            """
                invoke-static { p1 }, $TWITCH_AD_PROXY_CLASS->noteLoadSource(Ljava/lang/Object;)V
            """.trimIndent()
        )

        UsherPreloadUrlBuildFingerprint.method.rewriteAllReturnObjects { reg ->
            """
                invoke-static { $reg }, $TWITCH_AD_PROXY_CLASS->rewriteUrl(Ljava/lang/String;)Ljava/lang/String;
                move-result-object $reg
            """.trimIndent()
        }

        // Second player implementation (ExoPlayer-backed Ltv/twitch/android/shared/player/core/b;.A0):
        // p1 is v29 (> v15), v0 is free scratch at index 0.
        ExoCorePlayerLoadUriFingerprint.method.addInstructions(
            0,
            """
                move-object/from16 v0, p1
                invoke-static { v0 }, $TWITCH_AD_PROXY_CLASS->rewriteExoUri(Landroid/net/Uri;)Landroid/net/Uri;
                move-result-object v0
                move-object/from16 p1, v0
            """.trimIndent()
        )
    }
}
