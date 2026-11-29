package mutestudio.mutestudio.hook;

import mutestudio.mutestudio.MuteAuction;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.OfflinePlayer;

public final class PlaceholderApiHook {

    public static boolean enabled;

    private PlaceholderApiHook() {
    }

    public static String apply(OfflinePlayer p, String text) {
        String r = PlaceholderAPI.setPlaceholders(p, text);
        return r == null ? text : r;
    }

    public static void register(MuteAuction plugin) {
        new AuctionExpansion(plugin).register();
        enabled = true;
    }
}
