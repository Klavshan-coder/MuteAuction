package mutestudio.mutestudio.hook;

import mutestudio.mutestudio.MuteAuction;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

public final class AuctionExpansion extends PlaceholderExpansion {

    private final MuteAuction plugin;

    public AuctionExpansion(MuteAuction plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getIdentifier() {
        return "muteauction";
    }

    @Override
    public String getAuthor() {
        return "klavshan";
    }

    @Override
    public String getVersion() {
        return plugin.version();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        return plugin.placeholder(player, params);
    }
}
