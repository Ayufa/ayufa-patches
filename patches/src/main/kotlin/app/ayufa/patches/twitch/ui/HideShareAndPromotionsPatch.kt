package app.ayufa.patches.twitch.ui

import app.ayufa.patches.twitch.settings.twitchSettingsPatch
import app.ayufa.patches.twitch.shared.Constants.COMPATIBILITY_TWITCH
import app.ayufa.patches.twitch.shared.TWITCH_LANDING_ACTIVITY
import app.ayufa.patches.twitch.shared.TWITCH_STREAM_UI
import app.ayufa.patches.twitch.shared.addCheckedInstructions
import app.ayufa.patches.twitch.shared.addCheckedInstructionsWithLabels
import app.ayufa.patches.twitch.shared.argumentParam
import app.ayufa.patches.twitch.shared.argumentRegister
import app.ayufa.patches.twitch.shared.localsCount
import app.ayufa.patches.twitch.shared.registerName
import app.ayufa.patches.twitch.shared.thisParam
import app.ayufa.patches.twitch.shared.thisRegister
import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.resource.ResourceType
import app.morphe.patcher.resource.resourceId
import app.morphe.patcher.resourceLiteral
import app.morphe.patcher.string
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

// --- Player button fingerprints (Share, Clip, Cast) ---

internal object ClipButtonStateFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    strings = listOf("ClipButtonUiState(isClipButtonVisible=", ", isClippingEnabled="),
)

internal object CastButtonVisibilityFingerprint : Fingerprint(
    definingClass = "Landroidx/mediarouter/app/MediaRouteButton;",
    name = "setVisibility",
    returnType = "V",
    parameters = listOf("I"),
)

internal object CastButtonAttachedFingerprint : Fingerprint(
    definingClass = "Landroidx/mediarouter/app/MediaRouteButton;",
    name = "onAttachedToWindow",
    returnType = "V",
    parameters = emptyList(),
)

// --- Content label ("Intended for certain audiences") & mature warning fingerprints ---

internal object MatureLabelAcknowledgedFingerprint : Fingerprint(
    returnType = "Z",
    parameters = listOf("Ljava/lang/String;"),
    strings = listOf("override_mature_checks"),
)

internal object ContentLabelRenderFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("Ltv/twitch/android/core/mvp/viewdelegate/ViewDelegateState;"),
    filters = listOf(
        resourceLiteral(ResourceType.STRING, "ccl_disclosure_label"),
        resourceLiteral(ResourceType.STRING, "ccl_disclosure_label_error"),
    ),
)

internal object ContentLabelShowingFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    filters = listOf(string("MatureContent(matureContentTagNames=")),
)

internal object PlayerOverlayOptionsFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    strings = listOf(
        "PlayerOverlayOptions(isInfoOptionVisible=false, infoOptionContentDescription=null, isShareOptionVisible=",
        ", isClipOptionVisible=",
    ),
)

internal object SeekableOverlayShareFingerprint : Fingerprint(
    name = "<init>",
    returnType = "V",
    parameters = listOf("Landroid/content/Context;", "Landroid/view/View;", "L", "L", "L", "L"),
    filters = listOf(
        resourceLiteral(ResourceType.ID, "create_clip_button_compose_view"),
        resourceLiteral(ResourceType.ID, "share_button"),
        resourceLiteral(ResourceType.ID, "media_route_button"),
    ),
)

internal object VerticalShareActionFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("L", "L", "I"),
    filters = listOf(
        resourceLiteral(ResourceType.STRING, "share"),
        resourceLiteral(ResourceType.DRAWABLE, "share_android"),
    ),
)

// --- Bits ("Get Bits"), Leaderboards (Gift/Cheer ranking), and Player Tooltips ---

internal object ChatToolbarStateFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    filters = listOf(
        string("State(channelInfo="),
        string(", isBitsButtonVisible="),
        string(", isBitsSpendingTrayVisibleBasedOnInput="),
    ),
)

internal object OneChatStateFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    filters = listOf(
        string("State(isVisible="),
        string(", isBitsButtonVisible="),
        string(", isOneTapEnabled="),
    ),
)

internal object MessageInputConfigFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    strings = listOf("ConfigureMessageInput(isMessageInputEnabled=", ", isBitsPickerVisible="),
)

internal object LeaderboardSettingsFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    strings = listOf(
        "ChannelLeaderboardSettings(defaultLeaderboard=",
        ", isCheerEnabled=",
        ", isGiftSubEnabled=",
        ", isClipEnabled=",
    ),
)

internal object BottomControlsViewStateFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    strings = listOf(
        ", nextLandscapeChatMode=",
        ", isChatVisibilityToggleVisible=",
        ", isTooltipVisible=",
    ),
)

internal object ChatModeSnackbarFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("L"),
    filters = listOf(resourceLiteral(ResourceType.STRING, "one_chat_next_mode")),
)

// --- Promotion / upsell fingerprints ---

internal object SubscribeStateFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    filters = listOf(string("Subscribe(buttonStyle=")),
)

internal object GiftStateFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    filters = listOf(string("GiftASub(isEnabled="), string(", buttonStyle=")),
)

internal object ChatHeaderButtonsStateFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    strings = listOf("ButtonsEligibilityState(followState=", ", isBitsButtonEnabled="),
)

internal object StreamInfoButtonsStateFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    filters = listOf(string("Visible(buttons="), string(", onNotificationSettingSelected=")),
)

internal object ChannelPageStateFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    filters = listOf(string("UserProfile(model="), string(", canSubscribe=")),
)

internal object TurboIngressVisibleFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    filters = listOf(string("Visible(ingressType=")),
)

internal object TurboSignupFingerprint : Fingerprint(
    definingClass = TWITCH_LANDING_ACTIVITY,
    returnType = "V",
    parameters = emptyList(),
    filters = listOf(string("afterSignup"), string("turboSignupUpsellExperiment")),
)

internal object TurboAppStartActionFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    filters = listOf(string("TurboAppStartUpsell")),
)

@Suppress("unused")
val hideShareAndPromotionsPatch = bytecodePatch(
    name = "Hide share and promotions",
    description = "Hides the Share, Clip, and Cast buttons, content classification notices ('Intended for certain audiences'), and promotional upsells (Subscribe, Gift a Sub, Upgrade, Turbo) on stream screens, with independent toggles in Ayufa Settings.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_TWITCH)
    dependsOn(twitchSettingsPatch)

    execute {
        // 1. Share button (live overlay, VOD/clip overlay, vertical theatre)
        filterUiFlag(
            PlayerOverlayOptionsFingerprint,
            "PlayerOverlayOptions(isInfoOptionVisible=false, infoOptionContentDescription=null, isShareOptionVisible=",
            "$TWITCH_STREAM_UI->shareButtonVisible(Z)Z",
        )
        hideSeekableOverlayShare()
        VerticalShareActionFingerprint.method.addEarlyReturnIfEnabled(
            "$TWITCH_STREAM_UI->isHideShareEnabled()Z",
        )

        // 2. Clip button (live, VOD/clip, vertical theatre)
        filterUiFlag(
            ClipButtonStateFingerprint,
            "ClipButtonUiState(isClipButtonVisible=",
            "$TWITCH_STREAM_UI->clipButtonVisible(Z)Z",
        )
        filterUiFlag(
            PlayerOverlayOptionsFingerprint,
            ", isClipOptionVisible=",
            "$TWITCH_STREAM_UI->clipButtonVisible(Z)Z",
        )

        // 3. Cast button (AndroidX MediaRouteButton)
        val castVisMethod = CastButtonVisibilityFingerprint.method
        val castVisArgReg = castVisMethod.argumentRegister(0)
        val castVisParam = castVisMethod.argumentParam(0)
        if (castVisArgReg > 255) throw PatchException("Twitch: MediaRouteButton visibility register out of range")
        castVisMethod.addCheckedInstructions(
            0,
            """
                invoke-static/range { $castVisParam .. $castVisParam }, $TWITCH_STREAM_UI->castVisibility(I)I
                move-result $castVisParam
            """,
        )

        val castAttachMethod = CastButtonAttachedFingerprint.method
        val castThis = castAttachMethod.thisParam()
        castAttachMethod.addCheckedInstructions(
            0,
            "invoke-static/range { $castThis .. $castThis }, $TWITCH_STREAM_UI->hideCastButton(Landroid/view/View;)V",
        )

        // 4. Content classification label ("Intended for certain audiences") & mature warning
        hideContentLabel()
        MatureLabelAcknowledgedFingerprint.method.addReturnTrueIfEnabled(
            "$TWITCH_STREAM_UI->isHideContentLabelEnabled()Z",
        )

        // 5. Stream promotions (Subscribe, Gift a Sub, Upgrade, Turbo / Try Ad-Free)
        hideNativeSubscribeButtons()
        hideChatHeaderPromotions()
        hideStreamInfoPromotions()
        filterUiFlag(
            ChannelPageStateFingerprint,
            ", canSubscribe=",
            "$TWITCH_STREAM_UI->promotionVisible(Z)Z",
        )
        hideTurboIngress()
        TurboSignupFingerprint.method.addEarlyReturnIfEnabled(
            "$TWITCH_STREAM_UI->isHidePromotionsEnabled()Z",
        )
        hideTurboStartDialog()

        // 6. Bits purchase buttons ("ビッツを購入") in chat header & input
        filterUiFlag(ChatHeaderButtonsStateFingerprint, ", isBitsButtonEnabled=", "$TWITCH_STREAM_UI->bitsVisible(Z)Z")
        filterUiFlag(ChatToolbarStateFingerprint, ", isBitsButtonVisible=", "$TWITCH_STREAM_UI->bitsVisible(Z)Z")
        filterUiFlag(ChatToolbarStateFingerprint, ", isBitsSpendingTrayVisibleBasedOnInput=", "$TWITCH_STREAM_UI->bitsVisible(Z)Z")
        filterUiFlag(OneChatStateFingerprint, ", isBitsButtonVisible=", "$TWITCH_STREAM_UI->bitsVisible(Z)Z")
        filterUiFlag(OneChatStateFingerprint, ", isOneTapEnabled=", "$TWITCH_STREAM_UI->bitsVisible(Z)Z")
        filterUiFlag(MessageInputConfigFingerprint, ", isBitsPickerVisible=", "$TWITCH_STREAM_UI->bitsVisible(Z)Z")

        // 7. Gift / Cheer / Clip leaderboards above chat
        listOf(", isCheerEnabled=", ", isGiftSubEnabled=", ", isClipEnabled=").forEach { flag ->
            filterUiFlag(LeaderboardSettingsFingerprint, flag, "$TWITCH_STREAM_UI->leaderboardEnabled(Z)Z")
        }

        // 8. Suppress annoying player tap tooltip ("設定でチャットモードの切り替えとチャットの表示をカスタマイズ")
        filterUiFlag(BottomControlsViewStateFingerprint, ", isTooltipVisible=", "$TWITCH_STREAM_UI->playerTooltipVisible(Z)Z")
        hideChatModeSnackbar()
        hookTooltipPopupWindows()
        hookWindowManagerPopups()
    }
}

private data class PopupCallSite(
    val callIndex: Int,
    val popupReg: Int,
    val anchorViewReg: Int?,
)

private fun BytecodePatchContext.hookTooltipPopupWindows() {
    // Collect PopupWindow and all subclasses in the APK so custom TooltipPopup / Balloon subclasses are caught too.
    val popupClasses = mutableSetOf("Landroid/widget/PopupWindow;")
    var changed = true
    while (changed) {
        changed = false
        classDefForEach { classDef ->
            if (classDef.type !in popupClasses && classDef.superclass in popupClasses) {
                popupClasses += classDef.type
                changed = true
            }
        }
    }

    val invokeOpcodes = setOf(
        Opcode.INVOKE_VIRTUAL,
        Opcode.INVOKE_VIRTUAL_RANGE,
        Opcode.INVOKE_SUPER,
        Opcode.INVOKE_SUPER_RANGE,
    )

    val targets = mutableListOf<Triple<String, Method, List<PopupCallSite>>>()
    classDefForEach { classDef ->
        val cls = classDef.type
        if (cls.startsWith("Landroid/") ||
            cls.startsWith("Landroidx/appcompat/") ||
            cls.startsWith("Lcom/google/android/material/") ||
            cls.startsWith("Lapp/ayufa/")
        ) {
            return@classDefForEach
        }
        classDef.methods.forEach { method ->
            val insts = method.implementation?.instructions?.toList() ?: return@forEach
            val hits = mutableListOf<PopupCallSite>()
            insts.forEachIndexed { index, inst ->
                if (inst.opcode !in invokeOpcodes) return@forEachIndexed
                val ref = (inst as? ReferenceInstruction)?.reference as? MethodReference ?: return@forEachIndexed
                if (ref.definingClass in popupClasses &&
                    (ref.name == "showAsDropDown" || ref.name == "showAtLocation") &&
                    ref.returnType == "V"
                ) {
                    val regs = callArguments(inst)
                    if (regs.isEmpty()) return@forEachIndexed
                    val popupReg = regs[0]
                    val anchorReg = if (regs.size >= 2 &&
                        ref.parameterTypes.firstOrNull()?.toString() == "Landroid/view/View;"
                    ) {
                        regs[1]
                    } else {
                        null
                    }
                    hits += PopupCallSite(index, popupReg, anchorReg)
                }
            }
            if (hits.isNotEmpty()) {
                targets += Triple(cls, method, hits)
            }
        }
    }

    targets.forEach { (cls, origMethod, hits) ->
        val mutableMethod = mutableClassDefBy(cls).methods.single {
            it.name == origMethod.name &&
                it.parameterTypes == origMethod.parameterTypes &&
                it.returnType == origMethod.returnType
        }
        hits.sortedByDescending { it.callIndex }.forEach { site ->
            val popupName = mutableMethod.registerName(site.popupReg)
            val smali = if (site.anchorViewReg != null) {
                val anchorName = mutableMethod.registerName(site.anchorViewReg)
                """
                    invoke-static/range { $anchorName .. $anchorName }, $TWITCH_STREAM_UI->recordPopupAnchor(Landroid/view/View;)V
                    invoke-static/range { $popupName .. $popupName }, $TWITCH_STREAM_UI->onPopupShown(Landroid/widget/PopupWindow;)V
                """
            } else {
                """
                    invoke-static/range { $popupName .. $popupName }, $TWITCH_STREAM_UI->onPopupShown(Landroid/widget/PopupWindow;)V
                """
            }
            mutableMethod.addCheckedInstructions(site.callIndex + 1, smali)
        }
    }
}

private fun BytecodePatchContext.hookWindowManagerPopups() {
    val expectedParams = listOf("Landroid/view/View;", "Landroid/view/ViewGroup\$LayoutParams;")
    val invokeOpcodes = setOf(
        Opcode.INVOKE_INTERFACE,
        Opcode.INVOKE_INTERFACE_RANGE,
        Opcode.INVOKE_VIRTUAL,
        Opcode.INVOKE_VIRTUAL_RANGE,
    )

    val targets = mutableListOf<Triple<String, Method, List<Triple<Int, Int, Int>>>>()
    classDefForEach { classDef ->
        val cls = classDef.type
        if (cls.startsWith("Landroid/") || cls.startsWith("Lapp/ayufa/")) {
            return@classDefForEach
        }
        val includeViewManager = cls.startsWith("Landroidx/compose/ui/window/") ||
            cls.startsWith("Ltv/twitch/") ||
            cls.startsWith("Lcom/skydoves/")
        classDef.methods.forEach { method ->
            val insts = method.implementation?.instructions?.toList() ?: return@forEach
            val hits = mutableListOf<Triple<Int, Int, Int>>()
            insts.forEachIndexed { index, inst ->
                if (inst.opcode !in invokeOpcodes) return@forEachIndexed
                val ref = (inst as? ReferenceInstruction)?.reference as? MethodReference ?: return@forEachIndexed
                val isWindowMgr = ref.definingClass == "Landroid/view/WindowManager;"
                val isTargetViewMgr = includeViewManager && ref.definingClass == "Landroid/view/ViewManager;"
                if ((isWindowMgr || isTargetViewMgr) &&
                    ref.name == "addView" &&
                    ref.returnType == "V" &&
                    ref.parameterTypes.map { it.toString() } == expectedParams
                ) {
                    val regs = callArguments(inst)
                    if (regs.size >= 2) {
                        hits += Triple(index, regs[0], regs[1])
                    }
                }
            }
            if (hits.isNotEmpty()) {
                targets += Triple(cls, method, hits)
            }
        }
    }

    targets.forEach { (cls, origMethod, hits) ->
        val mutableMethod = mutableClassDefBy(cls).methods.single {
            it.name == origMethod.name &&
                it.parameterTypes == origMethod.parameterTypes &&
                it.returnType == origMethod.returnType
        }
        hits.sortedByDescending { it.first }.forEach { (callIndex, wmReg, viewReg) ->
            val wmName = mutableMethod.registerName(wmReg)
            val viewName = mutableMethod.registerName(viewReg)
            mutableMethod.addCheckedInstructions(
                callIndex + 1,
                """
                    invoke-static/range { $wmName .. $wmName }, $TWITCH_STREAM_UI->recordWindowManager(Ljava/lang/Object;)V
                    invoke-static/range { $viewName .. $viewName }, $TWITCH_STREAM_UI->onWindowViewAdded(Landroid/view/View;)V
                """,
            )
        }
    }
}

private fun BytecodePatchContext.hideChatModeSnackbar() {
    val method = ChatModeSnackbarFingerprint.method
    val instructions = method.implementation!!.instructions.toList()
    val created = instructions.filter { it.opcode == Opcode.NEW_INSTANCE }
        .map { ((it as ReferenceInstruction).reference as TypeReference).type }
        .toSet()
    val show = instructions.indices.singleOrNull { index ->
        val call = (instructions[index] as? ReferenceInstruction)?.reference as? MethodReference
        instructions[index].opcode == Opcode.INVOKE_VIRTUAL &&
            call != null &&
            call.definingClass in created &&
            call.parameterTypes.isEmpty() &&
            call.returnType == "V" &&
            instructions.getOrNull(index + 1)?.opcode == Opcode.RETURN_VOID
    } ?: throw PatchException("Twitch: unexpected chat mode snackbar")
    method.addCheckedInstructionsWithLabels(
        show,
        """
            goto :ayufa_skip_snackbar
        """,
        ExternalLabel("ayufa_skip_snackbar", method.getInstruction(show + 1)),
    )
}

private fun MutableMethod.addReturnTrueIfEnabled(predicateMethod: String) {
    if (localsCount() < 1) {
        throw PatchException("Twitch: method ${definingClass}->$name has no local register")
    }
    addCheckedInstructionsWithLabels(
        0,
        """
            invoke-static {}, $predicateMethod
            move-result v0
            if-eqz v0, :ayufa_continue_bool
            const/4 v0, 0x1
            return v0
        """,
        ExternalLabel("ayufa_continue_bool", getInstruction(0)),
    )
}

private fun BytecodePatchContext.hideContentLabel() {
    val render = ContentLabelRenderFingerprint.method
    val showing = ContentLabelShowingFingerprint.method.definingClass
    var type = classDefBy(render.definingClass)
    while (type.type != "Ltv/twitch/android/core/mvp/viewdelegate/BaseViewDelegate;") {
        type = classDefByOrNull(type.superclass ?: "")
            ?: throw PatchException("Twitch: content label delegate does not extend BaseViewDelegate")
    }
    val viewField = type.fields.singleOrNull {
        !AccessFlags.STATIC.isSet(it.accessFlags) && it.type == "Landroid/view/View;"
    } ?: throw PatchException("Twitch: BaseViewDelegate has no unique View field")
    if (render.localsCount() < 1) {
        throw PatchException("Twitch: content label render has no local register")
    }
    val selfParam = render.thisParam()
    val stateParam = render.argumentParam(0)
    render.addCheckedInstructionsWithLabels(
        0,
        """
            move-object/from16 v0, $stateParam
            instance-of v0, v0, $showing
            if-eqz v0, :ayufa_show_ccl
            move-object/from16 v0, $selfParam
            iget-object v0, v0, ${viewField.definingClass}->${viewField.name}:${viewField.type}
            invoke-static { v0 }, $TWITCH_STREAM_UI->hideContentLabel(Landroid/view/View;)Z
            move-result v0
            if-eqz v0, :ayufa_show_ccl
            return-void
        """,
        ExternalLabel("ayufa_show_ccl", render.getInstruction(0)),
    )
}

private fun MutableMethod.addEarlyReturnIfEnabled(predicateMethod: String) {
    if (localsCount() < 1) {
        throw PatchException("Twitch: method ${definingClass}->$name has no local register")
    }
    addCheckedInstructionsWithLabels(
        0,
        """
            invoke-static {}, $predicateMethod
            move-result v0
            if-eqz v0, :ayufa_continue
            return-void
        """,
        ExternalLabel("ayufa_continue", getInstruction(0)),
    )
}

private fun BytecodePatchContext.hideSeekableOverlayShare() {
    val method = SeekableOverlayShareFingerprint.method
    val instructions = method.implementation!!.instructions.toList()
    val id = resourceId(ResourceType.ID, "share_button")
    val lookup = instructions.indices.single {
        (instructions[it] as? WideLiteralInstruction)?.wideLiteral == id
    }
    val cast = (lookup + 1 until instructions.size).first { instructions[it].opcode == Opcode.CHECK_CAST }
    val store = cast + 1
    if (((instructions[cast] as ReferenceInstruction).reference as TypeReference).type != "Landroid/widget/ImageView;" ||
        instructions[store].opcode != Opcode.IPUT_OBJECT ||
        (instructions[store] as TwoRegisterInstruction).registerA != (instructions[cast] as OneRegisterInstruction).registerA
    ) {
        throw PatchException("Twitch: unexpected VOD overlay share button setup")
    }
    val reg = (instructions[store] as TwoRegisterInstruction).registerA
    val regName = method.registerName(reg)
    method.addCheckedInstructions(
        store + 1,
        "invoke-static/range { $regName .. $regName }, $TWITCH_STREAM_UI->hideShareButton(Landroid/view/View;)V",
    )
}

private fun BytecodePatchContext.hideNativeSubscribeButtons() {
    val subscribe = SubscribeStateFingerprint.method.definingClass
    val gift = GiftStateFingerprint.method.definingClass
    val state = classDefBy(subscribe).superclass
        ?: throw PatchException("Twitch: Subscribe state has no parent")
    if (classDefBy(gift).superclass != state) {
        throw PatchException("Twitch: Subscribe and Gift state parents differ")
    }
    val renderers = mutableListOf<Pair<String, String>>()
    classDefForEach { type ->
        type.methods.filter {
            it.parameterTypes.map { p -> p.toString() } == listOf(state) &&
                it.returnType == "V" &&
                !AccessFlags.STATIC.isSet(it.accessFlags)
        }.forEach { renderers += type.type to it.name }
    }
    val (type, name) = renderers.singleOrNull()
        ?: throw PatchException("Twitch: expected one native Subscribe renderer, found ${renderers.size}")
    val method = mutableClassDefBy(type).methods.single {
        it.name == name && it.parameterTypes.map { p -> p.toString() } == listOf(state)
    }
    val viewField = method.implementation!!.instructions.mapNotNull {
        ((it as? ReferenceInstruction)?.reference as? FieldReference)
            ?.takeIf { f -> f.definingClass == type && f.type == "Landroid/view/ViewGroup;" }
    }.distinctBy { it.toString() }.singleOrNull()
        ?: throw PatchException("Twitch: Subscribe renderer has no unique button ViewGroup")

    val locals = method.localsCount()
    val selfIdx = method.thisRegister()
    val argIdx = method.argumentRegister(0)
    val selfParam = method.thisParam()
    val argParam = method.argumentParam(0)
    if (locals < 1) {
        throw PatchException("Twitch: Subscribe renderer has no local registers")
    }
    if ((selfIdx >= 16 && locals < 2) || (argIdx >= 16 && locals < 3)) {
        throw PatchException("Twitch: Subscribe renderer lacks scratch low registers (locals=$locals)")
    }
    val thisReg = if (selfIdx < 16) selfParam else "v1"
    val stateReg = if (argIdx < 16) argParam else "v2"
    val prologue = buildString {
        if (selfIdx >= 16) appendLine("move-object/from16 v1, $selfParam")
        if (argIdx >= 16) appendLine("move-object/from16 v2, $argParam")
    }
    val visReg = if (argIdx < 16) argParam else "v2"
    method.addCheckedInstructionsWithLabels(
        0,
        """
            invoke-static {}, $TWITCH_STREAM_UI->isHidePromotionsEnabled()Z
            move-result v0
            if-eqz v0, :ayufa_keep_sub
            $prologue
            instance-of v0, $stateReg, $subscribe
            if-nez v0, :ayufa_hide_sub
            instance-of v0, $stateReg, $gift
            if-eqz v0, :ayufa_keep_sub
            :ayufa_hide_sub
            iget-object v0, $thisReg, $viewField
            const/16 $visReg, 0x8
            invoke-virtual { v0, $visReg }, Landroid/view/View;->setVisibility(I)V
            return-void
        """,
        ExternalLabel("ayufa_keep_sub", method.getInstruction(0)),
    )
}

private fun BytecodePatchContext.hideChatHeaderPromotions() {
    filterUiFlag(
        ChatHeaderButtonsStateFingerprint,
        ", canShowUpgradeButton=",
        "$TWITCH_STREAM_UI->promotionVisible(Z)Z",
    )
    val printer = ChatHeaderButtonsStateFingerprint.method
    val instructions = printer.implementation!!.instructions.toList()
    val label = instructions.indices.singleOrNull {
        ((instructions[it] as? ReferenceInstruction)?.reference as? StringReference)?.string == ", subscriptionState="
    } ?: throw PatchException("Twitch: chat header buttons state missing subscriptionState")
    val field = instructions.drop(label + 1).firstOrNull { it.opcode == Opcode.IGET_OBJECT }
        ?.let { (it as ReferenceInstruction).reference as FieldReference }
        ?.takeIf { it.definingClass == printer.definingClass }
        ?: throw PatchException("Twitch: chat header subscriptionState is not a field")

    val writes = mutableClassDefBy(field.definingClass).methods
        .filter { it.name == "<init>" }
        .flatMap { method ->
            method.implementation!!.instructions.withIndex().filter {
                it.value.opcode == Opcode.IPUT_OBJECT &&
                    (it.value as ReferenceInstruction).reference.toString() == field.toString()
            }.map { method to it }
        }
    val (constructor, write) = writes.singleOrNull()
        ?: throw PatchException("Twitch: expected one chat header subscriptionState write, found ${writes.size}")
    val reg = (write.value as TwoRegisterInstruction).registerA
    if (reg > 255) throw PatchException("Twitch: subscriptionState register exceeds 8-bit range")
    val regName = constructor.registerName(reg)
    constructor.addCheckedInstructions(
        write.index,
        """
            invoke-static/range { $regName .. $regName }, $TWITCH_STREAM_UI->subscriptionButtons(Ljava/lang/Enum;)Ljava/lang/Enum;
            move-result-object $regName
            check-cast $regName, ${field.type}
        """,
    )
}

private fun BytecodePatchContext.hideStreamInfoPromotions() {
    val state = StreamInfoButtonsStateFingerprint.method.definingClass
    val method = singleMethod("stream info buttons builder") { instruction ->
        instruction.opcode == Opcode.INVOKE_DIRECT && (instruction as ReferenceInstruction).reference.let {
            it is MethodReference && it.definingClass == state && it.name == "<init>"
        }
    }
    val instructions = method.implementation!!.instructions.toList()
    val flags = listOf("isSubscriptionEnabled", "isGiftingEnabled").map { name ->
        val call = instructions.indices.singleOrNull { index ->
            val ref = (instructions[index] as? ReferenceInstruction)?.reference as? MethodReference
            instructions[index].opcode == Opcode.INVOKE_VIRTUAL &&
                ref?.name == name &&
                ref.returnType == "Z" &&
                ref.parameterTypes.isEmpty()
        } ?: throw PatchException("Twitch: stream info buttons missing $name")
        if (instructions[call + 1].opcode != Opcode.MOVE_RESULT) {
            throw PatchException("Twitch: $name result not captured")
        }
        call + 1
    }.toMutableList()

    val upgrade = instructions.indices.singleOrNull { index ->
        instructions[index].opcode == Opcode.SGET_OBJECT &&
            namedClass(((instructions[index] as ReferenceInstruction).reference as FieldReference).type, "UpgradeSubButton")
    } ?: throw PatchException("Twitch: stream info buttons missing UpgradeSubButton")
    flags += listOf(upgrade - 2, upgrade + 2).singleOrNull { index ->
        val result = instructions.getOrNull(index)
        val test = instructions.getOrNull(index + 1)
        result?.opcode == Opcode.MOVE_RESULT &&
            test?.opcode == Opcode.IF_EQZ &&
            (test as OneRegisterInstruction).registerA == (result as OneRegisterInstruction).registerA
    } ?: throw PatchException("Twitch: unexpected stream info Upgrade flag")

    flags.sortedDescending().forEach { at ->
        val reg = (instructions[at] as OneRegisterInstruction).registerA
        if (reg > 255) throw PatchException("Twitch: stream info flag register exceeds 8-bit range")
        val regName = method.registerName(reg)
        method.addCheckedInstructions(
            at + 1,
            """
                invoke-static/range { $regName .. $regName }, $TWITCH_STREAM_UI->promotionVisible(Z)Z
                move-result $regName
            """,
        )
    }
}

private fun BytecodePatchContext.hideTurboIngress() {
    val visible = TurboIngressVisibleFingerprint.method.definingClass
    val family = classDefBy(visible).superclass
        ?: throw PatchException("Twitch: Turbo offer state has no parent")
    val method = singleMethod("Turbo offer") { instruction ->
        instruction.opcode == Opcode.NEW_INSTANCE &&
            (instruction as ReferenceInstruction).reference.toString() == visible
    }
    val instructions = method.implementation!!.instructions.toList()
    fun inFamily(type: String): Boolean {
        var current = classDefByOrNull(type)
        while (current != null) {
            if (current.superclass == family) return true
            current = current.superclass?.let { classDefByOrNull(it) }
        }
        return false
    }
    val hidden = instructions.filter { it.opcode == Opcode.SGET_OBJECT }
        .map { (it as ReferenceInstruction).reference as FieldReference }
        .filter { it.type != visible && it.type == it.definingClass && inFamily(it.type) }
        .distinctBy { it.toString() }
        .singleOrNull()
        ?: throw PatchException("Twitch: Turbo offer has no single hidden state")
    val init = instructions.indices.singleOrNull { index ->
        val ref = (instructions[index] as? ReferenceInstruction)?.reference as? MethodReference
        instructions[index].opcode in setOf(Opcode.INVOKE_DIRECT, Opcode.INVOKE_DIRECT_RANGE) &&
            ref?.definingClass == visible &&
            ref.name == "<init>"
    } ?: throw PatchException("Twitch: Turbo offer constructor not found")
    val reg = when (val call = instructions[init]) {
        is FiveRegisterInstruction -> call.registerC
        is RegisterRangeInstruction -> call.startRegister
        else -> throw PatchException("Twitch: unexpected Turbo offer constructor call")
    }
    if (reg > 255) throw PatchException("Twitch: Turbo offer register exceeds 8-bit range")

    // Fill TwitchStreamUi.turboIngressHidden() bridge stub.
    val stub = mutableClassDefBy(TWITCH_STREAM_UI).methods.singleOrNull { it.name == "turboIngressHidden" }
        ?: throw PatchException("Twitch: missing TwitchStreamUi.turboIngressHidden stub")
    stub.addCheckedInstructions(
        0,
        """
            sget-object v0, $hidden
            return-object v0
        """,
    )

    val regName = method.registerName(reg)
    method.addCheckedInstructions(
        init + 1,
        """
            invoke-static/range { $regName .. $regName }, $TWITCH_STREAM_UI->turboIngress(Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object $regName
            check-cast $regName, $family
        """,
    )
}

private fun BytecodePatchContext.hideTurboStartDialog() {
    val action = TurboAppStartActionFingerprint.method.definingClass
    val singleton = classDefBy(action).fields.single {
        AccessFlags.STATIC.isSet(it.accessFlags) && it.type == action
    }
    val reference = "$action->${singleton.name}:$action"
    val callers = mutableListOf<Pair<String, String>>()
    classDefForEach { type ->
        type.methods.filter { method ->
            method.implementation?.instructions?.any {
                it.opcode == Opcode.SGET_OBJECT && (it as ReferenceInstruction).reference.toString() == reference
            } == true
        }.forEach { callers += type.type to it.name }
    }
    val (type, name) = callers.singleOrNull()
        ?: throw PatchException("Twitch: expected one Turbo start dialog caller, found ${callers.size}")
    val method = mutableClassDefBy(type).methods.single { it.name == name }
    val instructions = method.implementation!!.instructions.toList()
    val start = instructions.indices.single {
        instructions[it].opcode == Opcode.SGET_OBJECT &&
            (instructions[it] as ReferenceInstruction).reference.toString() == reference
    }
    if (instructions[start + 1].opcode != Opcode.IGET_OBJECT ||
        instructions[start + 2].opcode != Opcode.INVOKE_VIRTUAL
    ) {
        throw PatchException("Twitch: unexpected Turbo dialog routing code")
    }
    val reg = (instructions[start] as OneRegisterInstruction).registerA
    if (reg > 255) throw PatchException("Twitch: Turbo dialog register exceeds 8-bit range")
    val regName = method.registerName(reg)
    method.addCheckedInstructionsWithLabels(
        start,
        """
            invoke-static {}, $TWITCH_STREAM_UI->isHidePromotionsEnabled()Z
            move-result $regName
            if-nez $regName, :ayufa_skip_turbo_dialog
        """,
        ExternalLabel("ayufa_skip_turbo_dialog", method.getInstruction(start + 3)),
    )
}

private fun BytecodePatchContext.filterUiFlag(fingerprint: Fingerprint, marker: String, filter: String) {
    val state = fingerprint.method
    val field = printedBooleanField(state, marker)
    if (field.definingClass != state.definingClass) {
        throw PatchException("Twitch: UI flag $marker belongs to another class")
    }
    val constructors = mutableClassDefBy(state.definingClass).methods.filter { it.name == "<init>" }
    var writes = 0
    constructors.forEach { method ->
        val points = method.implementation!!.instructions.withIndex().filter {
            it.value.opcode == Opcode.IPUT_BOOLEAN &&
                (it.value as ReferenceInstruction).reference.toString() == field.toString()
        }
        points.reversed().forEach { (index, instruction) ->
            val reg = (instruction as TwoRegisterInstruction).registerA
            if (reg > 255) throw PatchException("Twitch: UI flag register exceeds move-result range")
            val regName = method.registerName(reg)
            method.addCheckedInstructions(
                index,
                """
                    invoke-static/range { $regName .. $regName }, $filter
                    move-result $regName
                """,
            )
            writes++
        }
    }
    if (writes != 1) {
        throw PatchException("Twitch: expected one constructor write for $marker, found $writes")
    }
}

private fun printedBooleanField(state: Method, marker: String): FieldReference {
    val instructions = state.implementation!!.instructions.toList()
    val label = instructions.indices.singleOrNull { index ->
        ((instructions[index] as? ReferenceInstruction)?.reference as? StringReference)?.string == marker
    } ?: throw PatchException("Twitch: no unique $marker label")
    val labelReg = (instructions[label] as OneRegisterInstruction).registerA
    val call = (label + 1 until instructions.size).firstOrNull { labelReg in callArguments(instructions[it]) }
        ?: throw PatchException("Twitch: $marker is never printed")
    val (callArgs, types) = typedCallArguments(instructions[call])
    val position = callArgs.indexOf(labelReg)
    val (valueCall, valueReg) = if (position + 1 < types.size) {
        if (types[position + 1] != "Z") throw PatchException("Twitch: $marker is not followed by boolean")
        call to callArgs[position + 1]
    } else {
        val next = instructions.getOrNull(call + 1)
        val builder = if (next?.opcode == Opcode.MOVE_RESULT_OBJECT) {
            (next as OneRegisterInstruction).registerA
        } else {
            callArguments(instructions[call]).first()
        }
        val following = (call + 1 until instructions.size).firstOrNull {
            callArguments(instructions[it]).firstOrNull() == builder
        } ?: throw PatchException("Twitch: nothing printed after $marker")
        val (followingArgs, followingTypes) = typedCallArguments(instructions[following])
        val first = followingTypes.indexOfFirst { it == "Z" }
        if (first < 0) throw PatchException("Twitch: $marker is not followed by boolean")
        following to followingArgs[first]
    }
    val read = (valueCall - 1 downTo label + 1).firstOrNull { index ->
        val inst = instructions[index]
        inst !is FiveRegisterInstruction &&
            inst !is RegisterRangeInstruction &&
            (inst as? OneRegisterInstruction)?.registerA == valueReg
    }?.let { instructions[it] }
    if (read == null) {
        return instructions.drop(label + 1).firstOrNull { it.opcode == Opcode.IGET_BOOLEAN }
            ?.let { (it as ReferenceInstruction).reference as FieldReference }
            ?: throw PatchException("Twitch: no boolean field after $marker")
    }
    if (read.opcode != Opcode.IGET_BOOLEAN) {
        throw PatchException("Twitch: value printed after $marker is not a boolean field")
    }
    return (read as ReferenceInstruction).reference as FieldReference
}

private fun callArguments(instruction: Instruction): List<Int> = when (instruction) {
    is FiveRegisterInstruction -> listOf(
        instruction.registerC,
        instruction.registerD,
        instruction.registerE,
        instruction.registerF,
        instruction.registerG,
    ).take(instruction.registerCount)
    is RegisterRangeInstruction -> (instruction.startRegister until instruction.startRegister + instruction.registerCount).toList()
    else -> emptyList()
}

private fun typedCallArguments(instruction: Instruction): Pair<List<Int>, List<String>> {
    val ref = (instruction as ReferenceInstruction).reference as? MethodReference
        ?: throw PatchException("Twitch: unexpected toString call instruction")
    val regs = callArguments(instruction)
    val isStatic = instruction.opcode == Opcode.INVOKE_STATIC || instruction.opcode == Opcode.INVOKE_STATIC_RANGE
    val types = ref.parameterTypes.map { it.toString() }
    val values = if (isStatic) regs else regs.drop(1)
    if (values.size != types.size) throw PatchException("Twitch: unexpected toString call shape")
    return values to types
}

private fun BytecodePatchContext.singleMethod(what: String, matches: (Instruction) -> Boolean): MutableMethod {
    val found = mutableListOf<Pair<String, Method>>()
    classDefForEach { type ->
        type.methods.filter { method -> method.implementation?.instructions?.any(matches) == true }
            .forEach { found += type.type to it }
    }
    val (type, method) = found.singleOrNull()
        ?: throw PatchException("Twitch: expected one $what, found ${found.size}")
    return mutableClassDefBy(type).methods.single {
        it.name == method.name && it.parameterTypes == method.parameterTypes && it.returnType == method.returnType
    }
}

private fun BytecodePatchContext.namedClass(type: String, name: String): Boolean =
    classDefByOrNull(type)?.methods?.singleOrNull {
        it.name == "toString" && it.parameterTypes.isEmpty()
    }?.implementation?.instructions?.any {
        ((it as? ReferenceInstruction)?.reference as? StringReference)?.string == name
    } == true
