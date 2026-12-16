package app.ayufa.patches.twitch.settings

import app.ayufa.patches.twitch.shared.Constants.COMPATIBILITY_TWITCH
import app.ayufa.patches.twitch.shared.TWITCH_CHAT_ROOM_STATE
import app.ayufa.patches.twitch.shared.TWITCH_EXTENSION
import app.ayufa.patches.twitch.shared.TWITCH_FEATURES
import app.ayufa.patches.twitch.shared.TWITCH_I18N
import app.ayufa.patches.twitch.shared.TWITCH_SETTINGS
import app.ayufa.patches.twitch.shared.addCheckedInstructions
import app.ayufa.patches.twitch.shared.argumentParam
import app.ayufa.patches.twitch.shared.argumentRegister
import app.ayufa.patches.twitch.shared.registerName
import app.ayufa.patches.twitch.shared.thisParam
import app.ayufa.patches.twitch.shared.thisRegister
import app.morphe.patcher.Fingerprint
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.resource.ResourceType
import app.morphe.patcher.resource.resourceId
import app.morphe.patcher.resourceLiteral
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

private const val STRING = "Ljava/lang/String;"

internal object TwitchApplicationOnCreateFingerprint : Fingerprint(
    definingClass = "Ltv/twitch/android/app/consumer/TwitchApplication;",
    name = "onCreate",
    returnType = "V",
    parameters = emptyList(),
)

internal object SettingsAboutSectionFingerprint : Fingerprint(
    returnType = "V",
    filters = listOf(
        resourceLiteral(ResourceType.STRING, "system"),
        resourceLiteral(ResourceType.STRING, "community_guidelines"),
        resourceLiteral(ResourceType.STRING, "help"),
        resourceLiteral(ResourceType.STRING, "terms_of_service"),
        resourceLiteral(ResourceType.STRING, "privacy_notice"),
    ),
    custom = { method, _ -> AccessFlags.STATIC.isSet(method.accessFlags) },
)

internal object ChatViewDelegateRoomStateFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
    returnType = "V",
    parameters = listOf("L", "Landroid/view/View;", "Z", "L", "L"),
    filters = listOf(
        resourceLiteral(ResourceType.ID, "chat_message_input_view_container"),
        resourceLiteral(ResourceType.ID, "chat_header_container"),
        resourceLiteral(ResourceType.ID, "chat_main_content"),
    ),
)

internal object ChatRestrictionLabelRoomStateFingerprint : Fingerprint(
    returnType = "V",
    filters = listOf(
        resourceLiteral(ResourceType.STRING, "chat_input_label_login"),
        methodCall(definingClass = "Landroid/content/Context;", name = "getString"),
        resourceLiteral(ResourceType.STRING, "chat_input_label_emote"),
    ),
)

internal object IrcEventComponentsRoomStateFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    strings = listOf("IrcEventComponents(messageTags=", ", command="),
)

internal object IrcEventParserRoomStateFingerprint : Fingerprint(
    returnType = "L",
    parameters = listOf("L", "L", "L", "L", "Z"),
    strings = listOf("target-user-id", "target-msg-id", " but no target-msg-id in tags found"),
)

internal object TheatreRouteDecisionFingerprint : Fingerprint(
    definingClass = "Ltv/twitch/android/feature/discovery/feed/rn/theatre/RNTheatreRouteDecisionKt;",
    name = "rnTheatreRouteDecision",
    returnType = "Ltv/twitch/android/feature/discovery/feed/rn/theatre/RNTheatreRouteDecision;",
)

@Suppress("unused")
val twitchSettingsPatch = bytecodePatch(
    name = "Ayufa Twitch settings",
    description = "Adds a custom-designed Ayufa Settings screen to Twitch Settings with automatic multi-language support (10 languages), live Turbo playlist proxy health checks, server URL configuration, and runtime toggles for all Twitch features.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_TWITCH)

    extendWith(TWITCH_EXTENSION)

    execute {
        // Initialize Ayufa Twitch settings & activity lifecycle tracker on app startup.
        val appOnCreate = TwitchApplicationOnCreateFingerprint.method
        val appThis = appOnCreate.thisParam()
        appOnCreate.addCheckedInstructions(
            0,
            "invoke-static/range { $appThis .. $appThis }, $TWITCH_SETTINGS->init(Landroid/content/Context;)V",
        )

        // Inject the localized "Ayufa Settings" row into Twitch's Compose Settings screen (MainSettingsFragmentV2).
        val match = SettingsAboutSectionFingerprint
        val section = match.method
        val instructions = section.implementation!!.instructions.toList()
        fun rowCall(index: Int) = (instructions[index] as? ReferenceInstruction)?.reference as? MethodReference

        val privacyIndex = match.instructionMatches.last().index
        val rowIndex = (privacyIndex + 1 until instructions.size).firstOrNull { index ->
            instructions[index].opcode == Opcode.INVOKE_STATIC_RANGE && rowCall(index).let { call ->
                call != null && call.returnType == "V" && call.parameterTypes.map { it.toString() }.let {
                    it.size == 8 && it[0] == STRING && it[1] == STRING && it[3] == "I" && it[6] == "I" && it[7] == "I"
                }
            }
        } ?: throw PatchException("Twitch: could not locate Privacy Notice row in Settings screen")

        val row = rowCall(rowIndex)!!
        val function0 = row.parameterTypes[2].toString()
        val composer = row.parameterTypes[5].toString()

        val helperName = "ayufaTwitchSettingsRow"
        match.classDef.methods.add(
            ImmutableMethod(
                section.definingClass,
                helperName,
                listOf(ImmutableMethodParameter(composer, null, null)),
                "V",
                AccessFlags.PRIVATE.value or AccessFlags.STATIC.value,
                null,
                null,
                MutableMethodImplementation(9),
            ).toMutable().apply {
                addCheckedInstructions(
                    0,
                    """
                        invoke-static {}, $TWITCH_I18N->menuTitle()Ljava/lang/String;
                        move-result-object v0
                        const/4 v1, 0x0
                        const-class v2, $function0
                        invoke-static { v2 }, $TWITCH_SETTINGS->openAction(Ljava/lang/Class;)Ljava/lang/Object;
                        move-result-object v2
                        check-cast v2, $function0
                        const v3, ${resourceId(ResourceType.DRAWABLE, "ghost")}
                        const/4 v4, 0x0
                        move-object v5, p0
                        const/4 v6, 0x0
                        const/16 v7, 0x12
                        invoke-static/range { v0 .. v7 }, $row
                        return-void
                    """,
                )
            },
        )

        val composerRegister = (instructions[rowIndex] as RegisterRangeInstruction).startRegister + 5
        val composerRegName = section.registerName(composerRegister)
        section.addCheckedInstructions(
            rowIndex + 1,
            "invoke-static/range { $composerRegName .. $composerRegName }, " +
                "${section.definingClass}->$helperName($composer)V",
        )

        // Default built-in UX: show chat room-state notice (unique chat / 重複コメント禁止,
        // slow mode, etc.) briefly on stream open, then smoothly slide it down into the chat input bar.
        val chatDelegateInit = ChatViewDelegateRoomStateFingerprint.method
        val chatRootParam = chatDelegateInit.argumentParam(1)
        chatDelegateInit.addCheckedInstructions(
            0,
            "invoke-static/range { $chatRootParam .. $chatRootParam }, $TWITCH_CHAT_ROOM_STATE->attach(Landroid/view/View;)V",
        )

        val restrictionMethod = ChatRestrictionLabelRoomStateFingerprint.method
        val restrictionSelfReg = restrictionMethod.thisRegister()
        val restrictionSelf = restrictionMethod.thisParam()
        val restrictionInsts = restrictionMethod.implementation!!.instructions.toList()
        val restrictionThisOverwritten = restrictionInsts.any { inst ->
            inst !is FiveRegisterInstruction &&
                inst !is RegisterRangeInstruction &&
                (inst as? OneRegisterInstruction)?.registerA == restrictionSelfReg
        }
        if (!restrictionThisOverwritten) {
            restrictionInsts.indices.filter { restrictionInsts[it].opcode == Opcode.RETURN_VOID }
                .sortedDescending()
                .forEach { retIndex ->
                    restrictionMethod.addCheckedInstructions(
                        retIndex,
                        "invoke-static/range { $restrictionSelf .. $restrictionSelf }, " +
                            "$TWITCH_CHAT_ROOM_STATE->onRestrictionRendered(Ljava/lang/Object;)V",
                    )
                }
        }

        // Hook parsed IRC components (IrcEventComponents) so ROOMSTATE (@r9k=1;slow=...;followers-only=...)
        // is captured on every live stream open and mid-stream mode change, even when Native Twitch omits
        // a permanent banner for non-blocking room modes like Unique Chat.
        val componentsClass = IrcEventComponentsRoomStateFingerprint.classDef
        val componentsInit = mutableClassDefBy(componentsClass.type).methods.singleOrNull {
            it.name == "<init>" && it.parameterTypes.firstOrNull()?.toString() == "Ljava/util/Map;"
        } ?: throw PatchException("Twitch: could not locate IrcEventComponents constructor")
        val tagsParam = componentsInit.argumentParam(0)
        componentsInit.addCheckedInstructions(
            0,
            "invoke-static/range { $tagsParam .. $tagsParam }, $TWITCH_CHAT_ROOM_STATE->onIrcTags(Ljava/util/Map;)V",
        )

        val compThisReg = componentsInit.thisRegister()
        val compThisParam = componentsInit.thisParam()
        val initInsts = componentsInit.implementation!!.instructions.toList()
        val thisOverwritten = initInsts.any { inst ->
            inst !is FiveRegisterInstruction &&
                inst !is RegisterRangeInstruction &&
                (inst as? OneRegisterInstruction)?.registerA == compThisReg
        }
        if (!thisOverwritten) {
            initInsts.indices.filter { initInsts[it].opcode == Opcode.RETURN_VOID }
                .sortedDescending()
                .forEach { retIdx ->
                    componentsInit.addCheckedInstructions(
                        retIdx,
                        "invoke-static/range { $compThisParam .. $compThisParam }, " +
                            "$TWITCH_CHAT_ROOM_STATE->onIrcComponents(Ljava/lang/Object;)V",
                    )
                }
        }

        val parserMethod = IrcEventParserRoomStateFingerprint.method
        val parserCompParam = parserMethod.argumentParam(0)
        parserMethod.addCheckedInstructions(
            0,
            "invoke-static/range { $parserCompParam .. $parserCompParam }, " +
                "$TWITCH_CHAT_ROOM_STATE->onIrcComponents(Ljava/lang/Object;)V",
        )

        // Route live streams to Twitch's native Android player so live streams get
        // all native player/chat patches (reload button, button hiding, chat state auto-tuck, etc.).
        val routeMethod = TheatreRouteDecisionFingerprint.method
        val isLiveReg = routeMethod.argumentRegister(0)
        val isLiveParam = routeMethod.argumentParam(0)
        if (isLiveReg > 255) {
            throw PatchException("Twitch: rnTheatreRouteDecision register v$isLiveReg exceeds move-result range")
        }
        routeMethod.addCheckedInstructions(
            0,
            """
                invoke-static/range { $isLiveParam .. $isLiveParam }, $TWITCH_FEATURES->routeLiveToReactNative(Z)Z
                move-result $isLiveParam
            """,
        )
    }
}
