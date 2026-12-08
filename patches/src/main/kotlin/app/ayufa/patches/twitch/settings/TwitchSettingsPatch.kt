package app.ayufa.patches.twitch.settings

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.ayufa.patches.twitch.shared.Constants.COMPATIBILITY_TWITCH
import app.ayufa.patches.twitch.shared.TWITCH_SETTINGS_ENTRY_CLASS
import app.ayufa.patches.twitch.shared.rewriteAllReturnObjects
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction

/**
 * SettingsActivity `onResume()` used to capture the active SettingsActivity instance.
 * Verified against Twitch 32.3.0 (`regs=2, ins=1, p0=v1`).
 */
internal object SettingsActivityOnResumeFingerprint : Fingerprint(
    definingClass = "Ltv/twitch/android/settings/SettingsActivity;",
    name = "onResume",
    returnType = "V",
    parameters = listOf()
)

/**
 * Main viewer settings Compose section (`Lljd;.t`), called by `MainSettingsFragmentV2` -> `Lljd;.j`.
 * Renders the "Account" (`0x7f15003a`) and "Preferences" (`0x7f150fdb`) rows via `Lljd;.r(...)`.
 * Verified against Twitch 32.3.0 (`regs=28, ins=10`, `v7` = `Composer`, `v16`/`v17` free at `0x7f15003a`).
 */
internal object MainSettingsAccountSectionFingerprint : Fingerprint(
    definingClass = "Lljd;",
    name = "t",
    returnType = "V",
    parameters = listOf(
        "Z",
        "Lvji;",
        "Lvji;",
        "Lvji;",
        "Lvji;",
        "Lvji;",
        "Lvji;",
        "Lvji;",
        "Lcx9;",
        "I"
    )
)

/**
 * Base settings fragment used by legacy `MainSettingsFragment` fallback.
 * Verified against Twitch 32.3.0 (`onCreateView`: regs=4, ins=4, p0=v0).
 */
internal object BaseSettingsFragmentOnCreateViewFingerprint : Fingerprint(
    definingClass = "Ltv/twitch/android/shared/settings/BaseSettingsFragment;",
    name = "onCreateView",
    returnType = "Landroid/view/View;",
    parameters = listOf(
        "Landroid/view/LayoutInflater;",
        "Landroid/view/ViewGroup;",
        "Landroid/os/Bundle;"
    )
)

private const val ACCOUNT_STR_RES = 0x7f15003aL

@Suppress("unused")
val twitchSettingsPatch = bytecodePatch(
    name = "アプリ内設定画面を追加",
    description = "Twitch の設定一覧の「アカウント」の上に純正と同じ UI の「Ayufaパッチ設定」項目を追加し、" +
        "各パッチの ON/OFF や配信広告回避プロキシを再パッチなしで切り替えられるようにします。",
    default = true
) {
    compatibleWith(COMPATIBILITY_TWITCH)

    extendWith("extensions/twitch.mpe")

    execute {
        SettingsActivityOnResumeFingerprint.method.addInstructions(
            0,
            """
                invoke-static { p0 }, $TWITCH_SETTINGS_ENTRY_CLASS->registerSettingsActivity(Landroid/app/Activity;)V
            """.trimIndent()
        )

        MainSettingsAccountSectionFingerprint.method.apply {
            val insns = implementation?.instructions
                ?: throw PatchException("Lljd.t has no implementation")
            val accountStrIdx = insns.indexOfFirst { inst ->
                inst.opcode == Opcode.CONST &&
                    (inst as? WideLiteralInstruction)?.wideLiteral == ACCOUNT_STR_RES
            }
            if (accountStrIdx < 0) {
                throw PatchException("Account string resource (0x7f15003a) not found in Lljd.t")
            }

            addInstructions(
                accountStrIdx,
                """
                    move-object/from16 v16, v2
                    move/from16 v17, v3
                    const-string v2, "Ayufaパッチ設定"
                    const-string v3, "広告ブロック・自動受け取り・起動タブ"
                    invoke-static {}, $TWITCH_SETTINGS_ENTRY_CLASS->createOpenSettingsAction()Ljava/lang/Object;
                    move-result-object v4
                    check-cast v4, Lvji;
                    const v5, 0x7f0808db
                    const/4 v6, 0x0
                    const/4 v8, 0x0
                    const/16 v9, 0x10
                    invoke-static/range { v2 .. v9 }, Lljd;->r(Ljava/lang/String;Ljava/lang/String;Lvji;ILf5x;Lcx9;II)V
                    move-object/from16 v2, v16
                    move/from16 v3, v17
                """.trimIndent()
            )
        }

        BaseSettingsFragmentOnCreateViewFingerprint.method.apply {
            addInstructions(
                0,
                """
                    invoke-static { p0 }, $TWITCH_SETTINGS_ENTRY_CLASS->recordSettingsFragment(Ljava/lang/Object;)V
                """.trimIndent()
            )
            rewriteAllReturnObjects { reg ->
                """
                    invoke-static { $reg }, $TWITCH_SETTINGS_ENTRY_CLASS->wrapRecordedSettingsView(Landroid/view/View;)Landroid/view/View;
                    move-result-object $reg
                """.trimIndent()
            }
        }
    }
}
