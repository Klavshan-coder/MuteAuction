package mutestudio.mutestudio.menu.content;

import mutestudio.mutestudio.menu.session.MenuArguments;
import mutestudio.mutestudio.menu.template.MenuItem;
import mutestudio.mutestudio.menu.template.MenuTemplate;
import mutestudio.mutestudio.service.DeliveryService;
import mutestudio.mutestudio.service.ListingService;
import mutestudio.mutestudio.service.SlotService;
import mutestudio.mutestudio.text.Messenger;
import mutestudio.mutestudio.util.Format;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SellContent implements MenuContent {

    private static final String FILLER = "filler";
    private static final String CONFIRM = "confirm";
    private static final String CANCEL = "cancel";
    private static final String BLOCKED = "blocked";
    private static final int CONFIRM_FROM_END = 4;
    private static final int CANCEL_FROM_END = 6;

    private final MenuTemplate template;
    private final SlotService slots;
    private final ListingService listings;
    private final DeliveryService delivery;
    private final Messenger messenger;
    private final Set<Integer> area;
    private final Set<Integer> blocked = new HashSet<>();
    private Inventory inventory;
    private double price;
    private boolean completed;

    public SellContent(MenuTemplate template, SlotService slots, ListingService listings, DeliveryService delivery,
                       Messenger messenger) {
        this.template = template;
        this.slots = slots;
        this.listings = listings;
        this.delivery = delivery;
        this.messenger = messenger;
        this.area = Set.copyOf(template.area());
    }

    @Override
    public void arguments(Map<String, Object> args) {
        if (args.get(MenuArguments.PRICE) instanceof Number number) price = number.doubleValue();
    }

    @Override
    public boolean holdsItems() {
        return true;
    }

    @Override
    public boolean editable(int slot) {
        return !completed && area.contains(slot) && !blocked.contains(slot);
    }

    @Override
    public void prepare(Player viewer) {
        blocked.clear();
        int free = slots.freeSlots(viewer);
        List<Integer> ordered = template.area();
        for (int i = free; i < ordered.size(); i++) blocked.add(ordered.get(i));
    }

    @Override
    public void variables(Player viewer, Map<String, Object> out) {
        out.put("price", Format.price(price));
        String glyphs = template.sizeGlyphs();
        if (glyphs.isEmpty()) {
            out.put("size_glyph", "");
        } else {
            int rows = Math.max(1, (area.size() + 8) / 9);
            out.put("size_glyph", String.valueOf(glyphs.charAt(Math.min(glyphs.length(), rows) - 1)));
        }
    }

    @Override
    public void fill(Player viewer, MenuCanvas canvas) {
        inventory = canvas.inventory();
        MenuItem filler = template.section(FILLER);
        if (filler != null) {
            for (int slot = 0; slot < canvas.size(); slot++) {
                if (!area.contains(slot)) canvas.item(slot, filler);
            }
        }
        button(canvas, template.section(CONFIRM), canvas.size() - CONFIRM_FROM_END);
        button(canvas, template.section(CANCEL), canvas.size() - CANCEL_FROM_END);
        MenuItem blockedItem = template.section(BLOCKED);
        for (int slot : blocked) {
            if (blockedItem != null) canvas.item(slot, blockedItem);
            else canvas.raw(slot, null);
        }
    }

    private static void button(MenuCanvas canvas, MenuItem item, int fallback) {
        if (item == null) return;
        List<Integer> targets = item.slots().isEmpty() ? List.of(fallback) : item.slots();
        for (int slot : targets) canvas.item(slot, item);
    }

    private List<ItemStack> takeItems() {
        List<ItemStack> out = new ArrayList<>();
        if (inventory == null) return out;
        for (int slot : template.area()) {
            if (blocked.contains(slot)) continue;
            ItemStack stack = inventory.getItem(slot);
            if (stack != null && !stack.getType().isAir()) out.add(stack.clone());
            inventory.setItem(slot, null);
        }
        return out;
    }

    public void sell(Player viewer) {
        if (completed) return;
        completed = true;
        listings.sellItems(viewer, takeItems(), price);
        viewer.closeInventory();
    }

    @Override
    public void close(Player viewer, boolean death) {
        if (completed) return;
        boolean stored = false;
        for (ItemStack stack : takeItems()) {
            if (death) {
                delivery.store(viewer, stack);
                stored = true;
            } else if (!delivery.give(viewer, stack, false)) {
                stored = true;
            }
        }
        if (stored) messenger.send(viewer, "sell_qa_moved_to_vault");
    }
}
