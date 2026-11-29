package mutestudio.mutestudio.hook;

import org.bukkit.Bukkit;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

public final class LuckPermsHook {

    private boolean tried;
    private Object api;
    private Method getUserManager;
    private Method getUser;
    private Method getNodes;
    private Method getKey;
    private Method hasExpiry;
    private Method getExpiry;
    private Method getValue;

    private boolean init() {
        if (tried) return api != null;
        tried = true;
        try {
            if (!Bukkit.getPluginManager().isPluginEnabled("LuckPerms")) return false;
            Class<?> provider = Class.forName("net.luckperms.api.LuckPermsProvider");
            Class<?> lp = Class.forName("net.luckperms.api.LuckPerms");
            Class<?> um = Class.forName("net.luckperms.api.model.user.UserManager");
            Class<?> user = Class.forName("net.luckperms.api.model.user.User");
            Class<?> node = Class.forName("net.luckperms.api.node.Node");
            api = provider.getMethod("get").invoke(null);
            getUserManager = lp.getMethod("getUserManager");
            getUser = um.getMethod("getUser", UUID.class);
            getNodes = user.getMethod("getNodes");
            getKey = node.getMethod("getKey");
            hasExpiry = node.getMethod("hasExpiry");
            getExpiry = node.getMethod("getExpiry");
            getValue = node.getMethod("getValue");
        } catch (Throwable t) {
            api = null;
        }
        return api != null;
    }

    public void reset() {
        tried = false;
        api = null;
    }

    public long ttl(UUID player, String permission) {
        if (player == null || !init()) return 0;
        try {
            Object manager = getUserManager.invoke(api);
            Object user = getUser.invoke(manager, player);
            if (user == null) return 0;
            Collection<?> nodes = (Collection<?>) getNodes.invoke(user);
            long now = System.currentTimeMillis();
            long best = 0;
            for (Object n : nodes) {
                if (!permission.equalsIgnoreCase(String.valueOf(getKey.invoke(n)))) continue;
                if (!(Boolean) getValue.invoke(n) || !(Boolean) hasExpiry.invoke(n)) continue;
                Object exp = getExpiry.invoke(n);
                if (exp instanceof Instant i) best = Math.max(best, i.toEpochMilli() - now);
            }
            return Math.max(0, best);
        } catch (Throwable t) {
            return 0;
        }
    }
}
