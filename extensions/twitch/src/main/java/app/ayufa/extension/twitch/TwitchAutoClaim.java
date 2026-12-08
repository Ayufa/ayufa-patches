package app.ayufa.extension.twitch;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Automatically dispatches Twitch GraphQL mutations to claim:
 * - Channel Points bonus chests ({@code ClaimCommunityPointsMutation} / {@code Lf77;})
 * - Drops rewards ({@code ClaimDropRewardsMutation} / {@code Ls77;})
 * - Watch Streak milestone shares ({@code SendWatchStreakShareMutation} / {@code Ljqz;})
 */
public final class TwitchAutoClaim {

    private static volatile Object graphQlClient;
    private static final Set<String> CLAIMED_IDS =
            Collections.synchronizedSet(new LinkedHashSet<String>());

    private static volatile int pointsClaimed = 0;
    private static volatile int dropsClaimed = 0;
    private static volatile int streaksClaimed = 0;

    // Diagnostics: which stage of the claim chain was reached last, and the
    // last swallowed error, so a failure can be pinpointed from the status row.
    private static volatile int pointsHookFired = 0;
    private static volatile int pointsCtorFired = 0;
    private static volatile int claimSetFired = 0;
    private static volatile int activeClaimCtorFired = 0;
    private static volatile int streakCtorFired = 0;
    private static volatile int presenterFired = 0;
    private static volatile String lastStage = "-";
    private static volatile String lastError = "";

    private static void stage(String s) {
        lastStage = s;
    }

    private static void error(String where, Throwable t) {
        lastError = where + ": " + t.getClass().getSimpleName()
                + (t.getMessage() != null ? " " + t.getMessage() : "");
    }

    private TwitchAutoClaim() {
    }

    /** Captures Twitch's GraphQL client instance ({@code Llnj;}) upon construction. */
    public static void registerGraphQlClient(Object client) {
        if (client != null) {
            graphQlClient = client;
        }
    }

    // The community-points presenter (gd9) for the channel currently being
    // watched, captured at its channel-change lifecycle callback. Claiming
    // through the presenter's own claim method (gd9.G) makes the app run
    // its complete stock claim flow, including the UI state update that a
    // bare mutation dispatch cannot perform.
    private static volatile WeakReference<Object> claimPresenterRef;
    private static volatile String claimPresenterChannelId;

    /** Captures the community-points presenter and its channel id. */
    public static void registerClaimPresenter(Object presenter, Object channelInfo) {
        presenterFired++;
        if (presenter == null || channelInfo == null) {
            return;
        }
        try {
            Object tuid = channelInfo.getClass().getMethod("getTuid").invoke(channelInfo);
            if (tuid == null) {
                return;
            }
            Object idVal = tuid.getClass().getMethod("getId").invoke(tuid);
            if (idVal == null) {
                return;
            }
            claimPresenterRef = new WeakReference<Object>(presenter);
            claimPresenterChannelId = idVal.toString();
        } catch (Throwable ignored) {
        }
    }

    /**
     * Claims through the presenter's own claim method ({@code gd9.G}), which
     * dispatches the mutation with the real response mapper and updates the
     * points UI state (balance + chest) exactly like a manual tap.
     * ChatModeMetadata is passed as null: it only feeds the post-claim
     * tracking callback, and the claim itself is dispatched before that.
     */
    private static boolean claimViaPresenter(String channelId, String claimId) {
        WeakReference<Object> ref = claimPresenterRef;
        Object presenter = ref != null ? ref.get() : null;
        if (presenter == null || channelId == null
                || !channelId.equals(claimPresenterChannelId)) {
            return false;
        }
        try {
            // Verify gd9.b (cd9) still holds a non-null ChannelInfo in cd9.l;
            // otherwise gd9.G silently returns without dispatching the mutation.
            Field stateHolderField = presenter.getClass().getDeclaredField("b");
            stateHolderField.setAccessible(true);
            Object stateHolder = stateHolderField.get(presenter);
            if (stateHolder == null) {
                return false;
            }
            Field chInfoField = stateHolder.getClass().getDeclaredField("l");
            chInfoField.setAccessible(true);
            Object activeChannelInfo = chInfoField.get(stateHolder);
            if (activeChannelInfo == null) {
                return false;
            }

            ClassLoader cl = presenter.getClass().getClassLoader();
            Class<?> metaClass = Class.forName(
                    "tv.twitch.android.shared.one.chat.pub.ChatModeMetadata", false, cl);
            Method g = presenter.getClass().getMethod("G", String.class, metaClass);
            g.invoke(presenter, claimId, null);
            stage("presenter-claim");
            return true;
        } catch (Throwable t) {
            error("presenter", t);
            return false;
        }
    }

    /** Returns a compact summary of claimed rewards for the in-app status row. */
    public static String getStatusSummary() {
        return "自動受け取り: ポイント " + pointsClaimed
                + " / Drops " + dropsClaimed
                + " / 連続視聴 " + streaksClaimed
                + "\n診断: フック " + pointsHookFired + " / 生成 " + pointsCtorFired
                + " / 状態 " + claimSetFired + " / Active " + activeClaimCtorFired
                + " / 連続 " + streakCtorFired + " / プレゼンター " + presenterFired
                + " / クライアント " + (graphQlClient != null ? "有" : "無")
                + " / 段階 " + lastStage
                + (lastError.isEmpty() ? "" : " / " + lastError);
    }

    /** Auto-claims a Channel Points bonus chest when {@code ClaimAvailableModel} is returned. */
    public static void onChannelPointsClaimAvailable(Object claimAvailableModel) {
        pointsHookFired++;
        claimPoints(claimAvailableModel);
    }

    /**
     * Entry point hooked at {@code ClaimAvailableModel.<init>}: the model is
     * deserialized from the PubSub event, so its construction fires no matter
     * which consumer ends up displaying the chest.
     */
    public static void onClaimAvailableModelCreated(Object claimAvailableModel) {
        pointsCtorFired++;
        claimPoints(claimAvailableModel);
    }

    private static void claimPoints(Object claimAvailableModel) {
        stage("hook");
        if (claimAvailableModel == null) {
            return;
        }
        try {
            Class<?> cls = claimAvailableModel.getClass();
            Object idObj = cls.getMethod("getId").invoke(claimAvailableModel);
            Object chObj = cls.getMethod("getChannelId").invoke(claimAvailableModel);
            if (!(idObj instanceof String) || chObj == null) {
                return;
            }
            String claimId = (String) idObj;
            String channelId = null;
            try {
                Object idVal = chObj.getClass().getMethod("getId").invoke(chObj);
                if (idVal != null) {
                    channelId = idVal.toString();
                }
            } catch (Throwable ignored) {
            }
            if (channelId == null) {
                channelId = chObj.toString();
            }
            claimByIds(channelId, claimId, cls.getClassLoader());
        } catch (Throwable t) {
            error("points", t);
        }
    }

    /**
     * Entry point hooked at {@code CommunityPointsModel.setClaim}: the point
     * where an available chest enters the UI state. The ActiveClaimModel
     * argument carries the claim id (field {@code a}) and the channel info
     * (field {@code e}). This is downstream of the event handler, so it
     * fires whenever the chest state is populated.
     */
    public static void onClaimSet(Object stateModel, Object activeClaim) {
        claimSetFired++;
        if (stateModel == null || activeClaim == null) {
            return;
        }
        try {
            // Skip the post-claim state write (response already succeeded).
            try {
                Object status = stateModel.getClass().getMethod("getClaimStatus").invoke(stateModel);
                if (status != null && "SUCCESS".equals(status.toString())) {
                    return;
                }
            } catch (Throwable ignored) {
            }
            Field idField = activeClaim.getClass().getField("a");
            Field chField = activeClaim.getClass().getField("e");
            Object idObj = idField.get(activeClaim);
            Object channelInfo = chField.get(activeClaim);
            if (!(idObj instanceof String) || channelInfo == null) {
                return;
            }
            Object tuid = channelInfo.getClass().getMethod("getTuid").invoke(channelInfo);
            if (tuid == null) {
                return;
            }
            Object idVal = tuid.getClass().getMethod("getId").invoke(tuid);
            if (idVal == null) {
                return;
            }
            claimByIds(idVal.toString(), (String) idObj,
                    activeClaim.getClass().getClassLoader());
        } catch (Throwable t) {
            error("claimset", t);
        }
    }

    /**
     * Entry point hooked at {@code ActiveClaimModel.<init>} ({@code Ljd;.<init>}):
     * catches bonus chests constructed from both PubSub ({@code Lbd9;}) and initial
     * GraphQL load ({@code Lo08;}), even when {@code setClaim} or {@code gd9.M}
     * is never called.
     */
    public static void onActiveClaimCreated(Object activeClaim) {
        activeClaimCtorFired++;
        if (activeClaim == null) {
            return;
        }
        try {
            Field idField = activeClaim.getClass().getField("a");
            Field chField = activeClaim.getClass().getField("e");
            Object idObj = idField.get(activeClaim);
            Object channelInfo = chField.get(activeClaim);
            if (!(idObj instanceof String) || channelInfo == null) {
                return;
            }
            Object tuid = channelInfo.getClass().getMethod("getTuid").invoke(channelInfo);
            if (tuid == null) {
                return;
            }
            Object idVal = tuid.getClass().getMethod("getId").invoke(tuid);
            if (idVal == null) {
                return;
            }
            claimByIds(idVal.toString(), (String) idObj,
                    activeClaim.getClass().getClassLoader());
        } catch (Throwable t) {
            error("activeclaim", t);
        }
    }

    /** Claims a bonus chest by its ids, via the presenter when possible. */
    private static void claimByIds(String channelId, String claimId, ClassLoader cl) {
        if (!TwitchSettings.autoClaimPoints()) {
            stage("hook-gate");
            return;
        }
        String claimKey = "cp:" + claimId;
        if (channelId == null || claimId == null
                || channelId.isEmpty() || claimId.isEmpty()
                || !markClaimed(claimKey)) {
            return;
        }
        stage("ids-ok");
        boolean claimed = false;
        try {
            // Preferred path: the app's own claim flow (updates the UI too).
            if (claimViaPresenter(channelId, claimId)) {
                pointsClaimed++;
                claimed = true;
                return;
            }
            Class<?> inputClass = Class.forName("z67", false, cl);
            Object input = inputClass.getConstructor(String.class, String.class).newInstance(channelId, claimId);
            Class<?> mutClass = Class.forName("f77", false, cl);
            Object mutation = mutClass.getConstructor(inputClass).newInstance(input);
            stage("mutation-built");
            if (executeMutation(mutation)) {
                pointsClaimed++;
                claimed = true;
            }
        } catch (Throwable t) {
            error("claim", t);
        } finally {
            if (!claimed) {
                unmarkClaimed(claimKey);
            }
        }
    }

    /** Auto-claims a Drops reward when {@code DropsClaimContainer.getContainer()} produces a claim. */
    public static void onDropClaimAvailable(Object dropsClaim) {
        if (dropsClaim == null || !TwitchSettings.autoClaimDrops()) {
            return;
        }
        try {
            String dropInstanceId = null;
            try {
                Object val = dropsClaim.getClass().getMethod("getDropInstanceId").invoke(dropsClaim);
                if (val instanceof String) {
                    dropInstanceId = (String) val;
                }
            } catch (Throwable ignored) {
            }
            if (dropInstanceId == null) {
                Field f = dropsClaim.getClass().getDeclaredField("dropInstanceId");
                f.setAccessible(true);
                Object val = f.get(dropsClaim);
                if (val instanceof String) {
                    dropInstanceId = (String) val;
                }
            }
            String claimKey = "drop:" + dropInstanceId;
            if (dropInstanceId == null || dropInstanceId.isEmpty() || !markClaimed(claimKey)) {
                return;
            }

            boolean claimed = false;
            try {
                ClassLoader cl = dropsClaim.getClass().getClassLoader();
                Class<?> mutClass = Class.forName("s77", false, cl);
                Object mutation = mutClass.getConstructor(String.class).newInstance(dropInstanceId);
                if (executeMutation(mutation)) {
                    dropsClaimed++;
                    claimed = true;
                }
            } finally {
                if (!claimed) {
                    unmarkClaimed(claimKey);
                }
            }
        } catch (Throwable t) {
            error("drops", t);
        }
    }

    /** Auto-shares/claims a Watch Streak milestone when {@code dl9.emit} receives a streak update. */
    public static void onWatchStreakEmit(Object dl9Handler, Object watchStreakUpdate) {
        if (dl9Handler == null || watchStreakUpdate == null || !TwitchSettings.autoClaimWatchStreak()) {
            return;
        }
        try {
            Field chField = dl9Handler.getClass().getDeclaredField("a");
            chField.setAccessible(true);
            Object chObj = chField.get(dl9Handler);
            if (!(chObj instanceof String) || ((String) chObj).isEmpty()) {
                return;
            }
            String channelId = (String) chObj;

            Object data = watchStreakUpdate.getClass().getMethod("getData").invoke(watchStreakUpdate);
            if (data == null) {
                return;
            }
            Object wasResetObj = data.getClass().getMethod("getWasReset").invoke(data);
            if (Boolean.TRUE.equals(wasResetObj)) {
                return;
            }
            Object idObj = data.getClass().getMethod("getId").invoke(data);
            if (!(idObj instanceof String) || ((String) idObj).isEmpty()) {
                return;
            }
            String milestoneId = (String) idObj;
            String claimKey = "streak:" + milestoneId;
            if (!markClaimed(claimKey)) {
                return;
            }

            boolean claimed = false;
            try {
                ClassLoader cl = dl9Handler.getClass().getClassLoader();
                Class<?> jlsClass = Class.forName("jls", false, cl);
                Object jlsObj;
                try {
                    jlsObj = jlsClass.getConstructor(Object.class).newInstance("");
                } catch (Throwable ignored) {
                    jlsObj = jlsClass.getConstructor(Object.class).newInstance((Object) null);
                }
                Class<?> eqzClass = Class.forName("eqz", false, cl);
                Object eqzObj = eqzClass.getConstructor(jlsClass, String.class, String.class)
                        .newInstance(jlsObj, channelId, milestoneId);
                Class<?> jqzClass = Class.forName("jqz", false, cl);
                Object mutation = jqzClass.getConstructor(eqzClass).newInstance(eqzObj);
                if (executeMutation(mutation)) {
                    streaksClaimed++;
                    claimed = true;
                }
            } finally {
                if (!claimed) {
                    unmarkClaimed(claimKey);
                }
            }
        } catch (Throwable t) {
            error("streak", t);
        }
    }

    /**
     * Entry point hooked at {@code Ldc90;.<init>} (WatchStreak milestone model):
     * fires for both initial GraphQL load and PubSub updates.
     */
    public static void onWatchStreakModelCreated(Object model) {
        streakCtorFired++;
        if (model == null || !TwitchSettings.autoClaimWatchStreak()) {
            return;
        }
        try {
            Class<?> cls = model.getClass();
            Object typeObj = cls.getField("c").get(model);
            if (typeObj == null || !"WATCH_STREAK".equals(typeObj.toString())) {
                return;
            }
            boolean wasReset = cls.getField("g").getBoolean(model);
            if (wasReset) {
                return;
            }
            Object shareStatus = cls.getField("f").get(model);
            if (shareStatus != null && "SHARED".equalsIgnoreCase(shareStatus.toString())) {
                return;
            }
            Object idObj = cls.getField("a").get(model);
            Object chObj = cls.getField("b").get(model);
            if (!(idObj instanceof String) || !(chObj instanceof String)) {
                return;
            }
            String milestoneId = (String) idObj;
            String channelId = (String) chObj;
            if (milestoneId.isEmpty() || channelId.isEmpty()) {
                return;
            }
            String claimKey = "streak:" + milestoneId;
            if (!markClaimed(claimKey)) {
                return;
            }

            boolean claimed = false;
            try {
                ClassLoader cl = cls.getClassLoader();
                Class<?> jlsClass = Class.forName("jls", false, cl);
                Object jlsObj;
                try {
                    jlsObj = jlsClass.getConstructor(Object.class).newInstance("");
                } catch (Throwable ignored) {
                    jlsObj = jlsClass.getConstructor(Object.class).newInstance((Object) null);
                }
                Class<?> eqzClass = Class.forName("eqz", false, cl);
                Object eqzObj = eqzClass.getConstructor(jlsClass, String.class, String.class)
                        .newInstance(jlsObj, channelId, milestoneId);
                Class<?> jqzClass = Class.forName("jqz", false, cl);
                Object mutation = jqzClass.getConstructor(eqzClass).newInstance(eqzObj);
                if (executeMutation(mutation)) {
                    streaksClaimed++;
                    claimed = true;
                }
            } finally {
                if (!claimed) {
                    unmarkClaimed(claimKey);
                }
            }
        } catch (Throwable t) {
            error("streak-ctor", t);
        }
    }

    private static boolean markClaimed(String key) {
        synchronized (CLAIMED_IDS) {
            if (CLAIMED_IDS.contains(key)) {
                return false;
            }
            if (CLAIMED_IDS.size() >= 256) {
                Iterator<String> it = CLAIMED_IDS.iterator();
                if (it.hasNext()) {
                    it.next();
                    it.remove();
                }
            }
            CLAIMED_IDS.add(key);
            return true;
        }
    }

    private static void unmarkClaimed(String key) {
        synchronized (CLAIMED_IDS) {
            CLAIMED_IDS.remove(key);
        }
    }

    /** Invocation handler that also answers Object methods sanely. */
    private static Object handleObjectMethod(Object proxy, Method method, Object[] args) {
        String name = method.getName();
        if ("hashCode".equals(name)) {
            return System.identityHashCode(proxy);
        }
        if ("equals".equals(name)) {
            return proxy == (args != null && args.length > 0 ? args[0] : null);
        }
        if ("toString".equals(name)) {
            return "AyufaProxy";
        }
        return null;
    }

    private static boolean executeMutation(Object mutation) {
        Object client = graphQlClient;
        if (client == null || mutation == null) {
            stage("no-client");
            return false;
        }
        try {
            Class<?> clientClass = client.getClass();
            Method targetMethod = null;
            for (Method m : clientClass.getMethods()) {
                if (!"m".equals(m.getName())) {
                    continue;
                }
                Class<?>[] params = m.getParameterTypes();
                if (params.length == 4
                        && params[0].isAssignableFrom(clientClass)
                        && params[1].isAssignableFrom(mutation.getClass())
                        && params[2].isInterface()
                        && params[3] == int.class) {
                    targetMethod = m;
                    break;
                }
            }
            if (targetMethod == null) {
                stage("no-method");
                return false;
            }
            stage("method-found");

            Class<?> mapperIface = targetMethod.getParameterTypes()[2];
            Object mapperProxy = Proxy.newProxyInstance(
                    mapperIface.getClassLoader(),
                    new Class<?>[]{mapperIface},
                    new InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, Method method, Object[] args) {
                            if (method.getDeclaringClass() == Object.class) {
                                return handleObjectMethod(proxy, method, args);
                            }
                            return (args != null && args.length > 0) ? args[0] : null;
                        }
                    });

            // Llnj.m returns a Kotlin coroutines Flow, NOT an Rx type: the app
            // itself converts it with RxHelperKt.e(...) (which yields an Rx
            // Single) and only then subscribes. Mirror that exactly.
            Object flow = targetMethod.invoke(null, client, mutation, mapperProxy, 12);
            if (flow == null) {
                stage("no-flow");
                return false;
            }
            stage("invoked");

            ClassLoader cl = clientClass.getClassLoader();
            Class<?> rxHelper = Class.forName("tv.twitch.android.util.RxHelperKt", false, cl);
            Method convert = null;
            for (Method m : rxHelper.getMethods()) {
                if (!"e".equals(m.getName())
                        || !java.lang.reflect.Modifier.isStatic(m.getModifiers())) {
                    continue;
                }
                Class<?>[] params = m.getParameterTypes();
                if (params.length == 1 && params[0].isAssignableFrom(flow.getClass())) {
                    convert = m;
                    break;
                }
            }
            if (convert == null) {
                stage("no-convert");
                return false;
            }
            Object single = convert.invoke(null, flow);
            if (single == null) {
                stage("no-single");
                return false;
            }
            stage("converted");

            // Find subscribe(SingleObserver): prefer the public final method
            // (Lio/reactivex/u;.m(Lio/reactivex/v;)V) over the non-final
            // subscribeActual override (n) so RxJava error handling is intact.
            Method subscribeMethod = null;
            Method fallbackSubscribe = null;
            for (Method m : single.getClass().getMethods()) {
                if (m.getParameterCount() != 1 || m.getReturnType() != void.class) {
                    continue;
                }
                Class<?> p = m.getParameterTypes()[0];
                if (!p.isInterface()) {
                    continue;
                }
                Package pkg = p.getPackage();
                if (pkg == null || !"io.reactivex".equals(pkg.getName())) {
                    continue;
                }
                if (Modifier.isFinal(m.getModifiers())) {
                    subscribeMethod = m;
                    break;
                }
                if (fallbackSubscribe == null) {
                    fallbackSubscribe = m;
                }
            }
            if (subscribeMethod == null) {
                subscribeMethod = fallbackSubscribe;
            }
            if (subscribeMethod != null) {
                Class<?> p = subscribeMethod.getParameterTypes()[0];
                InvocationHandler noop = new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        if (method.getDeclaringClass() == Object.class) {
                            return handleObjectMethod(proxy, method, args);
                        }
                        return null;
                    }
                };
                Object observer = Proxy.newProxyInstance(
                        p.getClassLoader(), new Class<?>[]{p}, noop);
                subscribeMethod.invoke(single, observer);
                stage("subscribed");
                return true;
            }
            stage("no-subscribe");
        } catch (Throwable t) {
            error("exec", t);
        }
        return false;
    }
}
