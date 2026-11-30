package mutestudio.mutestudio.service;

import mutestudio.mutestudio.cache.TtlCache;
import mutestudio.mutestudio.config.PluginConfig;
import mutestudio.mutestudio.hook.EconomyProvider;
import mutestudio.mutestudio.text.Messenger;
import mutestudio.mutestudio.text.Placeholders;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.function.Supplier;

public final class AccessService {

    public static final String BYPASS_DELAY = "muteauction.bypass.delay";

    private final Supplier<PluginConfig> config;
    private final EconomyProvider economy;
    private final Messenger messenger;
    private final TtlCache<UUID, Boolean> recentlyJoined;

    public AccessService(Supplier<PluginConfig> config, EconomyProvider economy, Messenger messenger) {
        this.config = config;
        this.economy = economy;
        this.messenger = messenger;
        this.recentlyJoined = new TtlCache<>(joinDelay(), config.get().cache().maxPlayers());
    }

    private long joinDelay() {
        return Math.max(1, config.get().timings().joinDelay());
    }

    public void reload() {
        recentlyJoined.configure(joinDelay(), config.get().cache().maxPlayers());
    }

    public void joined(UUID player) {
        if (config.get().timings().joinDelay() > 0) recentlyJoined.put(player, Boolean.TRUE);
    }

    public void quit(UUID player) {
        recentlyJoined.invalidate(player);
    }

    public boolean ready(Player player) {
        if (!config.get().enabled() || !economy.ready()) {
            messenger.send(player, "auction_is_disabled");
            return false;
        }
        if (player.hasPermission(BYPASS_DELAY)) return true;
        long left = recentlyJoined.remainingMillis(player.getUniqueId());
        if (left > 0) {
            messenger.send(player, "post_join_use_delay", Placeholders.of("time", (long) Math.ceil(left / 1000.0)));
            return false;
        }
        return true;
    }

    public void cleanup() {
        recentlyJoined.cleanup();
    }

    public void clear() {
        recentlyJoined.invalidateAll();
    }
}
