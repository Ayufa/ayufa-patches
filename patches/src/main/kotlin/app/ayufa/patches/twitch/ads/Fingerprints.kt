package app.ayufa.patches.twitch.ads

import app.morphe.patcher.Fingerprint

private const val VIDEO_AD_PLAYER_CLASS =
    "Ltv/twitch/android/feature/discovery/feed/rn/runtime/TwitchRNVideoAdPlayer;"
private const val DISPLAY_AD_RESPONSE_CLASS =
    "Ltv/twitch/android/shared/ads/models/display/DisplayAdResponse;"
private const val BROWSE_DISPLAY_AD_RESPONSE_CLASS =
    "Ltv/twitch/android/shared/ads/models/edge/api/BrowseDisplayAdResponse;"

/** Parses VAST XML and initializes the discovery feed video ad player. Verified against 32.3.0. */
internal object VideoAdPlayerParseAndBuildFingerprint : Fingerprint(
    definingClass = VIDEO_AD_PLAYER_CLASS,
    name = "parseAndBuild",
    returnType = "V",
    parameters = listOf()
)

/** Builds the ExoPlayer instance for feed video ads. Verified against 32.3.0. */
internal object VideoAdPlayerBuildPlayerFingerprint : Fingerprint(
    definingClass = VIDEO_AD_PLAYER_CLASS,
    name = "buildPlayer",
    returnType = "V",
    parameters = listOf("Lx980;")
)

/** Activates playback on the feed video ad player. Verified against 32.3.0. */
internal object VideoAdPlayerApplyActiveFingerprint : Fingerprint(
    definingClass = VIDEO_AD_PLAYER_CLASS,
    name = "applyActive",
    returnType = "V",
    parameters = listOf()
)

/** Full-screen expandable ad activity. Verified against 32.3.0. */
internal object ExpandableAdsActivityOnCreateFingerprint : Fingerprint(
    definingClass = "Ltv/twitch/android/feature/expandable/ads/activity/ExpandableAdsActivity;",
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;")
)

/** Display ad HTML payload getter. Verified against 32.3.0. */
internal object DisplayAdGetHtmlContentFingerprint : Fingerprint(
    definingClass = DISPLAY_AD_RESPONSE_CLASS,
    name = "getHtmlContent",
    returnType = "Ljava/lang/String;",
    parameters = listOf()
)

/** Display ad impression tracking URL getter. Verified against 32.3.0. */
internal object DisplayAdGetImpressionUrlFingerprint : Fingerprint(
    definingClass = DISPLAY_AD_RESPONSE_CLASS,
    name = "getImpressionUrl",
    returnType = "Ljava/lang/String;",
    parameters = listOf()
)

/** Browse display ad HTML payload getter. Verified against 32.3.0. */
internal object BrowseDisplayAdGetCreativeHtmlFingerprint : Fingerprint(
    definingClass = BROWSE_DISPLAY_AD_RESPONSE_CLASS,
    name = "getCreativeHtml",
    returnType = "Ljava/lang/String;",
    parameters = listOf()
)

/** Browse display ad impression tracking URL getter. Verified against 32.3.0. */
internal object BrowseDisplayAdGetImpressionUrlFingerprint : Fingerprint(
    definingClass = BROWSE_DISPLAY_AD_RESPONSE_CLASS,
    name = "getImpressionUrl",
    returnType = "Ljava/lang/String;",
    parameters = listOf()
)

/** Audio ad pod list getter. Verified against 32.3.0. */
internal object AudioAdsPodGetAudioAdsFingerprint : Fingerprint(
    definingClass = "Ltv/twitch/android/shared/ads/models/AudioAdsPod;",
    name = "getAudioAds",
    returnType = "Ljava/util/List;",
    parameters = listOf()
)

/** Amazon IVS player entry point `load(MediaPlayer$LoadOptions)`. Verified against 32.3.0 (regs=11, ins=2, p0=v9, p1=v10). */
internal object CorePlayerLoadOptionsFingerprint : Fingerprint(
    definingClass = "Lcom/amazonaws/ivs/player/CorePlayerImpl;",
    name = "load",
    returnType = "V",
    parameters = listOf("Lcom/amazonaws/ivs/player/MediaPlayer\$LoadOptions;")
)

/** Amazon IVS player error handler `handleError(String, int, int, String)`. Verified against 32.3.0 (regs=6, ins=5, p0=v1..p4=v5). */
internal object CorePlayerHandleErrorFingerprint : Fingerprint(
    definingClass = "Lcom/amazonaws/ivs/player/CorePlayerImpl;",
    name = "handleError",
    returnType = "V",
    parameters = listOf(
        "Ljava/lang/String;",
        "I",
        "I",
        "Ljava/lang/String;"
    )
)

/** Amazon IVS player preload `preload(Uri, Source$Listener)`. Verified against 32.3.0 (regs=9, ins=3, p1=v7). */
internal object CorePlayerPreloadUriFingerprint : Fingerprint(
    definingClass = "Lcom/amazonaws/ivs/player/CorePlayerImpl;",
    name = "preload",
    returnType = "V",
    parameters = listOf(
        "Landroid/net/Uri;",
        "Lcom/amazonaws/ivs/player/Source\$Listener;"
    )
)

/** Amazon IVS preloaded source playback `loadSource(Source)`. Verified against 32.3.0 (regs=11, ins=2, p0=v9, p1=v10). */
internal object CorePlayerLoadSourceFingerprint : Fingerprint(
    definingClass = "Lcom/amazonaws/ivs/player/CorePlayerImpl;",
    name = "loadSource",
    returnType = "V",
    parameters = listOf("Lcom/amazonaws/ivs/player/Source;")
)
