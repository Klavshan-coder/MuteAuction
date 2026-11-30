package mutestudio.mutestudio.hook;

import org.bukkit.OfflinePlayer;

@FunctionalInterface
public interface ExternalPlaceholders {

    ExternalPlaceholders NONE = (player, text) -> text;

    String apply(OfflinePlayer player, String text);
}
