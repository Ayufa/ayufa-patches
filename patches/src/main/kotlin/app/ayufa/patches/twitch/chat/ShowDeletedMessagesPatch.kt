package app.ayufa.patches.twitch.chat

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.ayufa.patches.twitch.shared.Constants.COMPATIBILITY_TWITCH
import app.ayufa.patches.twitch.shared.TWITCH_SETTINGS_CLASS

/**
 * Resolves IRC command strings (including CLEARMSG and CLEARCHAT) to `wbm` enum values.
 * Verified against Twitch 32.3.0 (static, 6 registers, 1 parameter in p0).
 */
internal object IrcCommandParserFingerprint : Fingerprint(
    definingClass = "Lvbm;",
    name = "a",
    returnType = "Lwbm;",
    parameters = listOf("Ljava/lang/String;")
)

/**
 * Resolves chat action/event strings (including CLEARCHAT) to `p5c` enum values.
 * Verified against Twitch 32.3.0 (static, 6 registers, 1 parameter in p0).
 */
internal object ChatEventParserFingerprint : Fingerprint(
    definingClass = "Lo5c;",
    name = "a",
    returnType = "Lp5c;",
    parameters = listOf("Ljava/lang/String;")
)

@Suppress("unused")
val showDeletedMessagesPatch = bytecodePatch(
    name = "削除済みチャットメッセージを残す",
    description = "モデレーター等によるメッセージ削除（CLEARMSG / CLEARCHAT）イベントを無視し、" +
        "チャット欄から過去のメッセージが消えないようにします。有効・無効はアプリ内設定（Ayufaパッチ設定）で切り替えられます。",
    default = true
) {
    compatibleWith(COMPATIBILITY_TWITCH)

    extendWith("extensions/twitch.mpe")

    execute {
        IrcCommandParserFingerprint.method.addInstructions(
            0,
            """
                invoke-static {}, $TWITCH_SETTINGS_CLASS->showDeletedMessages()Z
                move-result v0
                if-eqz v0, :ayufa_irc_continue
                const-string v0, "CLEARMSG"
                invoke-virtual { v0, p0 }, Ljava/lang/String;->equalsIgnoreCase(Ljava/lang/String;)Z
                move-result v0
                if-nez v0, :ayufa_drop_clear_irc
                const-string v0, "CLEARCHAT"
                invoke-virtual { v0, p0 }, Ljava/lang/String;->equalsIgnoreCase(Ljava/lang/String;)Z
                move-result v0
                if-nez v0, :ayufa_drop_clear_irc
                goto :ayufa_irc_continue
                :ayufa_drop_clear_irc
                sget-object v0, Lwbm;->UNKNOWN:Lwbm;
                return-object v0
                :ayufa_irc_continue
                nop
            """
        )

        ChatEventParserFingerprint.method.addInstructions(
            0,
            """
                invoke-static {}, $TWITCH_SETTINGS_CLASS->showDeletedMessages()Z
                move-result v0
                if-eqz v0, :ayufa_chat_event_continue
                const-string v0, "CLEARCHAT"
                invoke-virtual { v0, p0 }, Ljava/lang/String;->equalsIgnoreCase(Ljava/lang/String;)Z
                move-result v0
                if-eqz v0, :ayufa_chat_event_continue
                sget-object v0, Lp5c;->UNKNOWN:Lp5c;
                return-object v0
                :ayufa_chat_event_continue
                nop
            """
        )
    }
}
