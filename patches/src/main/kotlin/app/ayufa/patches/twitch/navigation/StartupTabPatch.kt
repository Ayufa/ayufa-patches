package app.ayufa.patches.twitch.navigation

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.ayufa.patches.twitch.shared.Constants.COMPATIBILITY_TWITCH
import app.ayufa.patches.twitch.shared.TWITCH_STARTUP_TAB_CLASS

/**
 * Home feed tab presenter constructor (`Le5e;.<init>`).
 * Verified against Twitch 32.3.0 (`regs=56, ins=32`, `p5=v29` = `DiscoveryFeedPage`, `p31=v55` = `FragmentActivity`).
 */
internal object DiscoveryFeedHomePresenterInitFingerprint : Fingerprint(
    definingClass = "Le5e;",
    name = "<init>",
    returnType = "V",
    parameters = listOf(
        "Lach;",
        "Laic;",
        "Lanc;",
        "Lrde;",
        "Ltv/twitch/android/models/feed/DiscoveryFeedPage;",
        "Laic;",
        "Lanc;",
        "Lzrz;",
        "Z",
        "Luyt;",
        "Lflc;",
        "Ljc1;",
        "Luc1;",
        "Lflc;",
        "Lf5e;",
        "Lflc;",
        "Lbcr;",
        "Lgd50;",
        "Lq650;",
        "Lt550;",
        "Ltsw;",
        "Lqlo;",
        "Llx8;",
        "Lohk;",
        "Lqyd;",
        "Lk220;",
        "Lj100;",
        "Lx710;",
        "Lm810;",
        "Lq610;",
        "Landroidx/fragment/app/s;"
    )
)

/**
 * The app's own default-home-page provider (`Lqhk;.b()`).
 *
 * Its result is baked into the bottom-navigation home destination
 * (`Ll9o;.<init>` builds the home destination's arguments from it), so this
 * is the single chokepoint every home startup path consumes. Verified
 * against Twitch 32.3.0 (`regs=3`, `this=v2`; reads the
 * `default_home_page` experiment preference and otherwise returns Live).
 */
internal object DefaultHomePageProviderFingerprint : Fingerprint(
    definingClass = "Lqhk;",
    name = "b",
    returnType = "Ltv/twitch/android/models/feed/DiscoveryFeedPage;",
    parameters = listOf()
)

@Suppress("unused")
val startupTabPatch = bytecodePatch(
    name = "起動時のホームタブを選択可能にする",
    description = "アプリ起動時にホーム画面で最初に開くタブ（フォロー中・ライブ・クリップ）を" +
        "アプリ内の「Ayufaパッチ設定」から選択できるようにします。",
    default = true
) {
    compatibleWith(COMPATIBILITY_TWITCH)

    extendWith("extensions/twitch.mpe")

    execute {
        // Primary hook: replace the default home page at its provider.
        // v0 is safe scratch here: the original body's first write to v0 is
        // the move-result of its own first call, which still happens after
        // this prologue when the configured page is null (stock behavior).
        DefaultHomePageProviderFingerprint.method.addInstructions(
            0,
            """
                invoke-static {}, $TWITCH_STARTUP_TAB_CLASS->resolveConfiguredPage()Ljava/lang/Object;
                move-result-object v0
                if-eqz v0, :ayufa_default_home_stock
                check-cast v0, Ltv/twitch/android/models/feed/DiscoveryFeedPage;
                return-object v0
                :ayufa_default_home_stock
                nop
            """.trimIndent()
        )

        DiscoveryFeedHomePresenterInitFingerprint.method.addInstructions(
            0,
            """
                move-object/from16 v0, p31
                move-object/from16 v1, p5
                invoke-static { v0, v1 }, $TWITCH_STARTUP_TAB_CLASS->resolveInitialHomePage(Landroid/content/Context;Ljava/lang/Object;)Ljava/lang/Object;
                move-result-object v1
                check-cast v1, Ltv/twitch/android/models/feed/DiscoveryFeedPage;
                move-object/from16 p5, v1
            """.trimIndent()
        )
    }
}
