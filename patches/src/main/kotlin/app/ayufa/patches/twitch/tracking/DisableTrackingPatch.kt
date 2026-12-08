package app.ayufa.patches.twitch.tracking

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.ayufa.patches.twitch.shared.Constants.COMPATIBILITY_TWITCH
import app.ayufa.patches.twitch.shared.TWITCH_SETTINGS_CLASS
import app.ayufa.patches.twitch.shared.returnVoidIfEnabled
import com.android.tools.smali.dexlib2.AccessFlags

private const val COMSCORE_ANALYTICS_CLASS = "Lcom/comscore/Analytics;"
private const val SPADE_TRACKER_CLASS = "Lwm0;"

/**
 * Branch attribution event dispatcher inside the Spade tracker.
 * Verified against Twitch 32.3.0 (6 registers, 2 params, 4 locals).
 */
internal object SpadeBranchEventFingerprint : Fingerprint(
    definingClass = SPADE_TRACKER_CLASS,
    name = "c",
    returnType = "V",
    parameters = listOf("Ljava/lang/String;")
)

/**
 * Central Spade telemetry dispatcher.
 * Verified against Twitch 32.3.0 (21 registers, 5 parameters, 16 locals).
 */
internal object SpadeDispatchEventFingerprint : Fingerprint(
    definingClass = SPADE_TRACKER_CLASS,
    name = "d",
    returnType = "V",
    parameters = listOf(
        "Ljava/lang/String;",
        "Ljava/util/LinkedHashMap;",
        "Leqo;",
        "Z"
    )
)

@Suppress("unused")
val disableTwitchTrackingPatch = bytecodePatch(
    name = "トラッキング・解析を無効化",
    description = "ComScore 計測、Branch アトリビューション、および Spade 行動トラッキング送信を停止します" +
        "（Drops とチャンネルポイント加算に必要な minute-watched イベントのみ維持します）。" +
        "有効・無効はアプリ内設定（Ayufaパッチ設定）で切り替えられます。",
    default = true
) {
    compatibleWith(COMPATIBILITY_TWITCH)

    extendWith("extensions/twitch.mpe")

    execute {
        val comscore = mutableClassDefByOrNull(COMSCORE_ANALYTICS_CLASS)
            ?: throw PatchException("ComScore Analytics class not found")
        val comscoreMethods = comscore.methods.filter { method ->
            val impl = method.implementation
            val paramRegs = method.parameterTypes.sumOf {
                if (it == "J" || it == "D") 2 else 1
            } + if ((method.accessFlags and AccessFlags.STATIC.value) == 0) 1 else 0
            method.returnType == "V" &&
                (method.accessFlags and AccessFlags.NATIVE.value) == 0 &&
                method.name.startsWith("notify") &&
                impl != null &&
                impl.registerCount > paramRegs
        }
        if (comscoreMethods.isEmpty()) {
            throw PatchException("No ComScore Analytics entry points found")
        }
        comscoreMethods.forEachIndexed { index, method ->
            method.returnVoidIfEnabled("disableTracking", "ayufa_comscore_skip_$index")
        }

        SpadeBranchEventFingerprint.method.returnVoidIfEnabled(
            "disableTracking",
            "ayufa_branch_skip"
        )

        SpadeDispatchEventFingerprint.method.addInstructions(
            0,
            """
                invoke-static {}, $TWITCH_SETTINGS_CLASS->disableTracking()Z
                move-result v0
                if-eqz v0, :ayufa_allow_minute_watched
                const-string v0, "minute-watched"
                move-object/from16 v1, p1
                invoke-virtual { v0, v1 }, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
                move-result v0
                if-nez v0, :ayufa_allow_minute_watched
                return-void
                :ayufa_allow_minute_watched
                nop
            """
        )
    }
}
