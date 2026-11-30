package mutestudio.mutestudio.service;

import mutestudio.mutestudio.config.PluginConfig;
import org.bukkit.entity.Player;

import java.util.function.Supplier;

public final class SlotService {

    private final Supplier<PluginConfig> config;
    private final LotService lots;

    public SlotService(Supplier<PluginConfig> config, LotService lots) {
        this.config = config;
        this.lots = lots;
    }

    public int maxSlots(Player player) {
        PluginConfig.Slots slots = config.get().slots();
        int max = slots.base();
        for (PluginConfig.PermissionAmount limit : slots.limits()) {
            if (player.hasPermission(limit.permission())) max = Math.max(max, limit.amount());
        }
        for (PluginConfig.PermissionAmount bonus : slots.bonus()) {
            if (player.hasPermission(bonus.permission())) max += bonus.amount();
        }
        return max;
    }

    public int freeSlots(Player player) {
        return Math.max(0, maxSlots(player) - lots.activeCount(player.getUniqueId()));
    }
}
