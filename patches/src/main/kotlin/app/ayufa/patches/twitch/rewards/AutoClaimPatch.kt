package app.ayufa.patches.twitch.rewards

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.ayufa.patches.twitch.shared.Constants.COMPATIBILITY_TWITCH
import app.ayufa.patches.twitch.shared.TWITCH_AUTO_CLAIM_CLASS
import app.ayufa.patches.twitch.shared.rewriteAllReturnObjects
import com.android.tools.smali.dexlib2.Opcode

/** Twitch GraphQL client constructor (`Llnj;.<init>`). Verified against 32.3.0 (`regs=6, ins=6, p0=v0`). */
internal object GraphQlClientInitFingerprint : Fingerprint(
    definingClass = "Llnj;",
    name = "<init>",
    returnType = "V",
    parameters = listOf("Lck2;", "Ljb7;", "Lsb7;", "Lhv4;", "Lxoj;")
)

/**
 * GraphQL executor (`Llnj;.b`) — the suspend function every GraphQL
 * operation (queries included) funnels through, so hooking its entry
 * guarantees the client instance is captured early in any session.
 * Verified against 32.3.0.
 */
internal object GraphQlExecutorFingerprint : Fingerprint(
    definingClass = "Llnj;",
    name = "b",
    returnType = "Ljava/lang/Object;",
    parameters = listOf(
        "Lcsq;",
        "Lkotlin/jvm/functions/Function1;",
        "Z",
        "Z",
        "Leea;"
    )
)

/** Channel Points bonus claim container getter. Verified against 32.3.0. */
internal object ClaimAvailableModelGetterFingerprint : Fingerprint(
    definingClass = "Ltv/twitch/android/models/communitypoints/ClaimAvailableContainer;",
    name = "getClaimAvailableModel",
    returnType = "Ltv/twitch/android/models/communitypoints/ClaimAvailableModel;",
    parameters = listOf()
)

/**
 * Channel Points claim model constructor. The model is deserialized from
 * the PubSub event, so its construction fires regardless of which consumer
 * displays the chest (the container getter turned out not to be called in
 * every session). Verified against 32.3.0.
 */
internal object ClaimAvailableModelInitFingerprint : Fingerprint(
    definingClass = "Ltv/twitch/android/models/communitypoints/ClaimAvailableModel;",
    name = "<init>",
    returnType = "V",
    parameters = listOf(
        "Ljava/lang/String;",
        "Ltv/twitch/android/models/Tuid;",
        "Ltv/twitch/android/models/Tuid;",
        "Ltv/twitch/android/models/communitypoints/PointGain;"
    )
)

/**
 * Community-points presenter channel-change callback (`Lgd9;.M`). Fires
 * when the points UI for a channel is created, so the extension can claim
 * through the presenter's own claim method (which also updates the UI).
 * Verified against 32.3.0.
 */
internal object ClaimPresenterChannelFingerprint : Fingerprint(
    definingClass = "Lgd9;",
    name = "M",
    returnType = "V",
    parameters = listOf("Ltv/twitch/android/models/channel/ChannelInfo;")
)

/**
 * Community-points UI state claim setter (`CommunityPointsModel.setClaim`).
 * The event handler converts an available chest into an ActiveClaimModel
 * and stores it here, so this is the funnel where the chest enters the UI
 * state. Verified against 32.3.0.
 */
internal object CommunityPointsModelSetClaimFingerprint : Fingerprint(
    definingClass = "Ltv/twitch/android/models/communitypoints/CommunityPointsModel;",
    name = "setClaim",
    returnType = "V",
    parameters = listOf("Ljd;")
)

/** Drops claim container getter. Verified against 32.3.0. */
internal object DropsClaimContainerGetterFingerprint : Fingerprint(
    definingClass = "Ltv/twitch/android/shared/drops/model/DropsClaimPubSubResponse\$DropsClaimContainer;",
    name = "getContainer",
    returnType = "Ltv/twitch/android/shared/drops/model/DropsClaim;",
    parameters = listOf()
)

/** Watch Streak PubSub flow emitter (`Ldl9;.emit`). Verified against 32.3.0 (`regs=13, ins=3, p0=v10, p1=v11`). */
internal object WatchStreakPubSubEmitFingerprint : Fingerprint(
    definingClass = "Ldl9;",
    name = "emit",
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;", "Lcea;")
)

/** ActiveClaimModel constructor (`Ljd;.<init>`, `regs=6, ins=6, p0=v0`). Verified against 32.3.0. */
internal object ActiveClaimModelInitFingerprint : Fingerprint(
    definingClass = "Ljd;",
    name = "<init>",
    returnType = "V",
    parameters = listOf(
        "Ljava/lang/String;",
        "I",
        "I",
        "Ljava/util/List;",
        "Ltv/twitch/android/models/channel/ChannelInfo;"
    )
)

/** WatchStreak milestone model constructor (`Ldc90;.<init>`, `regs=8, ins=8, p0=v0`). Verified against 32.3.0. */
internal object WatchStreakModelInitFingerprint : Fingerprint(
    definingClass = "Ldc90;",
    name = "<init>",
    returnType = "V",
    parameters = listOf(
        "Ljava/lang/String;",
        "Ljava/lang/String;",
        "Laup;",
        "Ljava/lang/String;",
        "Ljava/lang/Long;",
        "Ldup;",
        "Z"
    )
)

@Suppress("unused")
val autoClaimPatch = bytecodePatch(
    name = "ポイント・Drops・連続視聴を自動受け取り",
    description = "配信視聴中のチャンネルポイントボーナス・Drops報酬・連続視聴ボーナスを自動で受け取ります。" +
        "項目ごとの ON/OFF はアプリ内の「Ayufaパッチ設定」から切り替えられます。",
    default = true
) {
    compatibleWith(COMPATIBILITY_TWITCH)

    extendWith("extensions/twitch.mpe")

    execute {
        // Instance method: p0 is the client itself. Runs for every GraphQL
        // operation, so the client is captured long before a bonus appears.
        GraphQlExecutorFingerprint.method.addInstructions(
            0,
            """
                invoke-static { p0 }, $TWITCH_AUTO_CLAIM_CLASS->registerGraphQlClient(Ljava/lang/Object;)V
            """.trimIndent()
        )

        GraphQlClientInitFingerprint.method.apply {
            val insns = implementation?.instructions
                ?: throw PatchException("Llnj.<init> has no implementation")
            val returnIndex = insns.indexOfFirst { it.opcode == Opcode.RETURN_VOID }
            if (returnIndex < 0) {
                throw PatchException("No return-void found in Llnj.<init>")
            }
            addInstructions(
                returnIndex,
                """
                    invoke-static { p0 }, $TWITCH_AUTO_CLAIM_CLASS->registerGraphQlClient(Ljava/lang/Object;)V
                """.trimIndent()
            )
        }

        ClaimAvailableModelGetterFingerprint.method.rewriteAllReturnObjects { reg ->
            """
                invoke-static { $reg }, $TWITCH_AUTO_CLAIM_CLASS->onChannelPointsClaimAvailable(Ljava/lang/Object;)V
            """.trimIndent()
        }

        // Instance method: p0 is the presenter, p1 the channel info.
        ClaimPresenterChannelFingerprint.method.addInstructions(
            0,
            """
                invoke-static { p0, p1 }, $TWITCH_AUTO_CLAIM_CLASS->registerClaimPresenter(Ljava/lang/Object;Ljava/lang/Object;)V
            """.trimIndent()
        )

        // Instance method: p0 is the state model, p1 the ActiveClaimModel.
        CommunityPointsModelSetClaimFingerprint.method.addInstructions(
            0,
            """
                invoke-static { p0, p1 }, $TWITCH_AUTO_CLAIM_CLASS->onClaimSet(Ljava/lang/Object;Ljava/lang/Object;)V
            """.trimIndent()
        )

        ClaimAvailableModelInitFingerprint.method.apply {
            val insns = implementation?.instructions
                ?: throw PatchException("ClaimAvailableModel.<init> has no implementation")
            val returnIndex = insns.indexOfFirst { it.opcode == Opcode.RETURN_VOID }
            if (returnIndex < 0) {
                throw PatchException("No return-void found in ClaimAvailableModel.<init>")
            }
            addInstructions(
                returnIndex,
                """
                    invoke-static { p0 }, $TWITCH_AUTO_CLAIM_CLASS->onClaimAvailableModelCreated(Ljava/lang/Object;)V
                """.trimIndent()
            )
        }

        DropsClaimContainerGetterFingerprint.method.rewriteAllReturnObjects { reg ->
            """
                invoke-static { $reg }, $TWITCH_AUTO_CLAIM_CLASS->onDropClaimAvailable(Ljava/lang/Object;)V
            """.trimIndent()
        }

        WatchStreakPubSubEmitFingerprint.method.addInstructions(
            0,
            """
                invoke-static { p0, p1 }, $TWITCH_AUTO_CLAIM_CLASS->onWatchStreakEmit(Ljava/lang/Object;Ljava/lang/Object;)V
            """.trimIndent()
        )

        // ActiveClaimModel.<init>: fires for both PubSub (bd9) and GraphQL initial load (o08).
        ActiveClaimModelInitFingerprint.method.apply {
            val insns = implementation?.instructions
                ?: throw PatchException("Ljd.<init> has no implementation")
            val returnIndex = insns.indexOfFirst { it.opcode == Opcode.RETURN_VOID }
            if (returnIndex < 0) {
                throw PatchException("No return-void found in Ljd.<init>")
            }
            addInstructions(
                returnIndex,
                """
                    invoke-static { p0 }, $TWITCH_AUTO_CLAIM_CLASS->onActiveClaimCreated(Ljava/lang/Object;)V
                """.trimIndent()
            )
        }

        // WatchStreak milestone model.<init>: fires for both GraphQL initial load and PubSub.
        WatchStreakModelInitFingerprint.method.apply {
            val insns = implementation?.instructions
                ?: throw PatchException("Ldc90.<init> has no implementation")
            val returnIndex = insns.indexOfFirst { it.opcode == Opcode.RETURN_VOID }
            if (returnIndex < 0) {
                throw PatchException("No return-void found in Ldc90.<init>")
            }
            addInstructions(
                returnIndex,
                """
                    invoke-static { p0 }, $TWITCH_AUTO_CLAIM_CLASS->onWatchStreakModelCreated(Ljava/lang/Object;)V
                """.trimIndent()
            )
        }
    }
}
