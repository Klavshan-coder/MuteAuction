package mutestudio.mutestudio.hook;

import me.clip.placeholderapi.PlaceholderAPI;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

public final class PlaceholderHook implements ExternalPlaceholders {

    private static final String IDENTIFIER = "muteauction";
    private static final String AUTHOR = "klavshan";

    private final Expansion expansion;

    public PlaceholderHook(String version, AuctionPlaceholders placeholders) {
        this.expansion = new Expansion(version, placeholders);
    }

    public void register() {
        expansion.register();
    }

    public void unregister() {
        expansion.unregister();
    }

    @Override
    public String apply(OfflinePlayer player, String text) {
        String result = PlaceholderAPI.setPlaceholders(player, text);
        return result == null ? text : result;
    }

    private static final class Expansion extends PlaceholderExpansion {

        private final String version;
        private final AuctionPlaceholders placeholders;

        private Expansion(String version, AuctionPlaceholders placeholders) {
            this.version = version;
            this.placeholders = placeholders;
        }

        @Override
        public String getIdentifier() {
            return IDENTIFIER;
        }

        @Override
        public String getAuthor() {
            return AUTHOR;
        }

        @Override
        public String getVersion() {
            return version;
        }

        @Override
        public boolean persist() {
            return true;
        }

        @Override
        public String onRequest(OfflinePlayer player, String params) {
            return placeholders.resolve(player, params);
        }
    }
}
