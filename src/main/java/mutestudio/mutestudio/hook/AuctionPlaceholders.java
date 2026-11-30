package mutestudio.mutestudio.hook;

import mutestudio.mutestudio.service.LotService;
import mutestudio.mutestudio.service.SlotService;
import mutestudio.mutestudio.text.DurationFormatter;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

public final class AuctionPlaceholders {

    private static final String PERMISSION_TTL = "lp_ttl_";
    private static final String FORMAT_MILLIS = "ms_format_";

    private final LotService lots;
    private final SlotService slots;
    private final DurationFormatter durations;
    private volatile PermissionExpiry expiry = PermissionExpiry.NONE;

    public AuctionPlaceholders(LotService lots, SlotService slots, DurationFormatter durations) {
        this.lots = lots;
        this.slots = slots;
        this.durations = durations;
    }

    public void expiry(PermissionExpiry expiry) {
        this.expiry = expiry == null ? PermissionExpiry.NONE : expiry;
    }

    public String resolve(OfflinePlayer player, String params) {
        if (params == null) return null;
        if (params.startsWith(PERMISSION_TTL)) {
            return String.valueOf(player == null ? 0 : expiry.remaining(player.getUniqueId(), params.substring(PERMISSION_TTL.length())));
        }
        if (params.startsWith(FORMAT_MILLIS)) {
            try {
                return durations.format(Long.parseLong(params.substring(FORMAT_MILLIS.length()).trim()));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        Player online = player == null ? null : player.getPlayer();
        return switch (params) {
            case "lots_total" -> String.valueOf(lots.activeTotal());
            case "active_lots" -> player == null ? "0" : String.valueOf(lots.activeCount(player.getUniqueId()));
            case "vault_items" -> player == null ? "0" : String.valueOf(lots.storage(player.getUniqueId(), false).size());
            case "max_slots" -> online == null ? "0" : String.valueOf(slots.maxSlots(online));
            case "free_slots" -> online == null ? "0" : String.valueOf(slots.freeSlots(online));
            default -> null;
        };
    }
}
