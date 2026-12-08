package app.ayufa.extension.twitch;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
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

    private TwitchAutoClaim() {
    }

    /** Captures Twitch's GraphQL client instance ({@code Llnj;}) upon construction. */
    public static void registerGraphQlClient(Object client) {
        if (client != null) {
            graphQlClient = client;
        }
    }

    /** Returns a compact summary of claimed rewards for the in-app status row. */
    public static String getStatusSummary() {
        return "自動受け取り: ポイント " + pointsClaimed
                + " / Drops " + dropsClaimed
                + " / 連続視聴 " + streaksClaimed;
    }

    /** Auto-claims a Channel Points bonus chest when {@code ClaimAvailableModel} is returned. */
    public static void onChannelPointsClaimAvailable(Object claimAvailableModel) {
        if (claimAvailableModel == null || !TwitchSettings.autoClaimPoints()) {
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
            String channelId = chObj.toString();
            if (claimId.isEmpty() || channelId.isEmpty() || !markClaimed("cp:" + claimId)) {
                return;
            }

            ClassLoader cl = claimAvailableModel.getClass().getClassLoader();
            Class<?> inputClass = Class.forName("z67", false, cl);
            Object input = inputClass.getConstructor(String.class, String.class).newInstance(channelId, claimId);
            Class<?> mutClass = Class.forName("f77", false, cl);
            Object mutation = mutClass.getConstructor(inputClass).newInstance(input);
            if (executeMutation(mutation)) {
                pointsClaimed++;
            }
        } catch (Throwable ignored) {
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
            if (dropInstanceId == null || dropInstanceId.isEmpty() || !markClaimed("drop:" + dropInstanceId)) {
                return;
            }

            ClassLoader cl = dropsClaim.getClass().getClassLoader();
            Class<?> mutClass = Class.forName("s77", false, cl);
            Object mutation = mutClass.getConstructor(String.class).newInstance(dropInstanceId);
            if (executeMutation(mutation)) {
                dropsClaimed++;
            }
        } catch (Throwable ignored) {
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
            if (!markClaimed("streak:" + milestoneId)) {
                return;
            }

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
            }
        } catch (Throwable ignored) {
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

    private static boolean executeMutation(Object mutation) {
        Object client = graphQlClient;
        if (client == null || mutation == null) {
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
                return false;
            }

            Class<?> mapperIface = targetMethod.getParameterTypes()[2];
            Object mapperProxy = Proxy.newProxyInstance(
                    mapperIface.getClassLoader(),
                    new Class<?>[]{mapperIface},
                    new InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, Method method, Object[] args) {
                            return (args != null && args.length > 0) ? args[0] : null;
                        }
                    });

            Object observable = targetMethod.invoke(null, client, mutation, mapperProxy, 12);
            if (observable == null) {
                return false;
            }

            for (Method m : observable.getClass().getMethods()) {
                if (!"subscribe".equals(m.getName())) {
                    continue;
                }
                Class<?>[] params = m.getParameterTypes();
                if (params.length == 2 && params[0].isInterface() && params[1].isInterface()) {
                    InvocationHandler noop = new InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, Method method, Object[] args) {
                            return null;
                        }
                    };
                    Object onNext = Proxy.newProxyInstance(
                            params[0].getClassLoader(), new Class<?>[]{params[0]}, noop);
                    Object onError = Proxy.newProxyInstance(
                            params[1].getClassLoader(), new Class<?>[]{params[1]}, noop);
                    m.invoke(observable, onNext, onError);
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
