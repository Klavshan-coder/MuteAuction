package mutestudio.mutestudio.hook;

import mutestudio.mutestudio.cache.TtlCache;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;

import java.time.Instant;
import java.util.UUID;

public final class LuckPermsHook implements PermissionExpiry {

    private static final long CACHE_TTL = 1000L;

    private record Key(UUID player, String permission) {
    }

    private final LuckPerms api;
    private final TtlCache<Key, Long> expiries;

    public LuckPermsHook(int cacheSize) {
        this.api = LuckPermsProvider.get();
        this.expiries = new TtlCache<>(CACHE_TTL, cacheSize);
    }

    @Override
    public long remaining(UUID player, String permission) {
        if (player == null) return 0;
        long expiresAt = expiries.get(new Key(player, permission.toLowerCase(java.util.Locale.ROOT)), this::lookup);
        return Math.max(0, expiresAt - System.currentTimeMillis());
    }

    private long lookup(Key key) {
        User user = api.getUserManager().getUser(key.player());
        if (user == null) return 0L;
        long best = 0;
        for (Node node : user.getNodes()) {
            if (!node.getValue() || !node.hasExpiry() || !key.permission().equalsIgnoreCase(node.getKey())) continue;
            Instant expiry = node.getExpiry();
            if (expiry != null) best = Math.max(best, expiry.toEpochMilli());
        }
        return best;
    }

    public void cleanup() {
        expiries.cleanup();
    }

    public void clear() {
        expiries.invalidateAll();
    }
}
