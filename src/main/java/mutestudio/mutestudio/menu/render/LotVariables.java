package mutestudio.mutestudio.menu.render;

import mutestudio.mutestudio.config.LangConfig;
import mutestudio.mutestudio.model.AuctionLot;
import mutestudio.mutestudio.text.DurationFormatter;
import mutestudio.mutestudio.text.ItemNames;
import mutestudio.mutestudio.util.Format;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.function.Supplier;

public final class LotVariables {

    private final ItemNames names;
    private final DurationFormatter durations;
    private final Supplier<LangConfig> lang;

    public LotVariables(ItemNames names, DurationFormatter durations, Supplier<LangConfig> lang) {
        this.names = names;
        this.durations = durations;
        this.lang = lang;
    }

    public void put(AuctionLot lot, Map<String, Object> out) {
        long now = System.currentTimeMillis();
        boolean active = lot.isActive(now);
        ItemStack item = lot.item();
        out.put("price", Format.price(lot.price()));
        out.put("unit_price", Format.price(lot.unitPrice()));
        out.put("seller_name", lot.sellerName() == null ? "?" : lot.sellerName());
        out.put("expires", active ? durations.format(lot.expires() - now) : "-");
        out.put("lot_status", lang.get().get(active ? "lot.status.lot" : "lot.status.vault"));
        out.put("item_name_no_colors", names.plainName(item));
        out.put("item_type", names.displayName(item));
        out.put("count", item.getAmount());
        out.put("count_suffix", item.getAmount() > 1 ? " x" + item.getAmount() : "");
    }
}
