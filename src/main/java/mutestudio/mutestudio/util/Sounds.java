package mutestudio.mutestudio.util;

import org.bukkit.entity.Player;

import java.util.Locale;

public final class Sounds {

    private Sounds() {
    }

    public static void play(Player player, String spec) {
        if (player == null || spec == null || spec.isBlank()) return;
        String[] parts = spec.trim().split("\\s+");
        float volume = parts.length > 1 ? parse(parts[1]) : 1f;
        float pitch = parts.length > 2 ? parse(parts[2]) : 1f;
        player.playSound(player.getLocation(), parts[0].toLowerCase(Locale.ROOT), volume, pitch);
    }

    private static float parse(String value) {
        try {
            return Float.parseFloat(value);
        } catch (NumberFormatException e) {
            return 1f;
        }
    }
}
