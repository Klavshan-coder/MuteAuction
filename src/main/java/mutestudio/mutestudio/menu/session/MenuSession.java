package mutestudio.mutestudio.menu.session;

import mutestudio.mutestudio.menu.action.Action;
import mutestudio.mutestudio.menu.action.ActionContext;
import mutestudio.mutestudio.menu.content.MenuCanvas;
import mutestudio.mutestudio.menu.content.MenuContent;
import mutestudio.mutestudio.menu.template.AnimationStep;
import mutestudio.mutestudio.menu.template.MenuItem;
import mutestudio.mutestudio.menu.template.MenuKind;
import mutestudio.mutestudio.menu.template.MenuTemplate;
import mutestudio.mutestudio.model.AuctionLot;
import mutestudio.mutestudio.text.Components;
import mutestudio.mutestudio.util.Sounds;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class MenuSession {

    private static final long CLICK_INTERVAL = 80L;
    private static final String OUTDATED = "outdated_lot";

    private record LotSlot(AuctionLot lot, MenuItem section) {
    }

    private record VisualSlot(ItemStack stack, long until) {
    }

    private final UUID viewer;
    private final MenuTemplate template;
    private final MenuSession parent;
    private final MenuContent content;
    private final MenuToolkit toolkit;
    private final Map<String, Object> args;
    private final Map<Integer, MenuItem> placed = new HashMap<>();
    private final Map<Integer, MenuItem> animated = new HashMap<>();
    private final Map<Integer, LotSlot> lotSlots = new HashMap<>();
    private final Map<Integer, VisualSlot> visuals = new HashMap<>();
    private final Canvas canvas = new Canvas();
    private Map<String, Object> variables = Map.of();
    private MenuHolder holder;
    private Inventory inventory;
    private String title;
    private boolean active;
    private long tick;
    private long lastActivity = System.currentTimeMillis();
    private long lastClick;
    private int lastClickSlot = -1;

    public MenuSession(UUID viewer, MenuTemplate template, MenuSession parent, MenuContent content, MenuToolkit toolkit,
                       Map<String, Object> openArgs) {
        this.viewer = viewer;
        this.template = template;
        this.parent = parent;
        this.content = content;
        this.toolkit = toolkit;
        this.args = new HashMap<>(template.args());
        arguments(openArgs);
    }

    public void arguments(Map<String, Object> openArgs) {
        if (openArgs == null || openArgs.isEmpty()) return;
        content.arguments(openArgs);
        openArgs.forEach((key, value) -> {
            if (!key.startsWith(MenuArguments.INTERNAL_PREFIX)) args.put(key, value);
        });
    }

    public UUID viewer() {
        return viewer;
    }

    public MenuTemplate template() {
        return template;
    }

    public MenuSession parent() {
        return parent;
    }

    public MenuContent content() {
        return content;
    }

    public boolean active() {
        return active;
    }

    public boolean owns(MenuHolder candidate) {
        return candidate == holder;
    }

    public boolean holdsItems() {
        return content.holdsItems();
    }

    public boolean editable(int slot) {
        return content.editable(slot);
    }

    public long idleSince() {
        return lastActivity;
    }

    public boolean needsTick() {
        return template.needsTick() || !visuals.isEmpty();
    }

    void touch() {
        lastActivity = System.currentTimeMillis();
    }

    public void show(Player player) {
        touch();
        content.update(player);
        variables = variables(player);
        boolean reuse = holder != null && content.holdsItems();
        if (!reuse) {
            if (holder == null) content.prepare(player);
            createInventory();
            animated.clear();
            visuals.clear();
            tick = 0;
            render(player);
        }
        active = true;
        player.openInventory(inventory);
        if (!reuse && template.onOpen() != Action.NONE) {
            run(template.onOpen(), player, new HashMap<>(variables), -1, content.lot());
            refresh(player);
        }
    }

    public void refresh(Player player) {
        if (!active || inventory == null) return;
        content.update(player);
        variables = variables(player);
        String nextTitle = toolkit.text().apply(template.title(), player, variables);
        if (!content.holdsItems() && !nextTitle.equals(title)) {
            createInventory();
            render(player);
            player.openInventory(inventory);
            return;
        }
        render(player);
    }

    private void createInventory() {
        Player player = Bukkit.getPlayer(viewer);
        title = toolkit.text().apply(template.title(), player, variables);
        holder = new MenuHolder(this);
        inventory = Bukkit.createInventory(holder, template.size(), Components.parse(title));
        holder.bind(inventory);
    }

    private Map<String, Object> variables(Player player) {
        Map<String, Object> out = new HashMap<>(args);
        out.put("player_name", player.getName());
        content.variables(player, out);
        return out;
    }

    private void render(Player player) {
        if (content.holdsItems()) {
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                if (!content.editable(slot)) inventory.setItem(slot, null);
            }
        } else {
            inventory.clear();
        }
        placed.clear();
        lotSlots.clear();
        canvas.player = player;
        content.fill(player, canvas);
        for (MenuItem item : template.items().values()) {
            if (item.slots().isEmpty()) continue;
            MenuItem resolved = toolkit.items().resolve(item, player, variables);
            if (resolved == null) continue;
            ItemStack stack = toolkit.items().build(resolved, player, variables);
            for (int slot : resolved.slots()) {
                if (!inBounds(slot)) continue;
                inventory.setItem(slot, stack);
                placed.put(slot, item);
                lotSlots.remove(slot);
            }
        }
        animated.forEach((slot, item) -> place(player, slot, item));
        visuals.forEach((slot, visual) -> inventory.setItem(slot, visual.stack()));
    }

    private boolean inBounds(int slot) {
        return slot >= 0 && slot < inventory.getSize();
    }

    private void place(Player player, int slot, MenuItem item) {
        if (!inBounds(slot)) return;
        MenuItem resolved = toolkit.items().resolve(item, player, variables);
        if (resolved == null) {
            inventory.setItem(slot, null);
            placed.remove(slot);
            return;
        }
        inventory.setItem(slot, toolkit.items().build(resolved, player, variables));
        placed.put(slot, item);
        lotSlots.remove(slot);
    }

    public void update(Player player, int slot) {
        MenuItem item = placed.get(slot);
        if (item == null || inventory == null) return;
        variables = variables(player);
        place(player, slot, item);
    }

    public void tick(Player player) {
        if (!active || inventory == null) return;
        long current = tick++;
        List<AnimationStep> steps = template.animation().get(current);
        if (steps != null) {
            for (AnimationStep step : steps) animate(player, step);
        }
        if (current > 0) {
            for (Map.Entry<Integer, MenuItem> entry : new ArrayList<>(placed.entrySet())) {
                MenuItem item = entry.getValue();
                if (item.ticking() && current % item.tickSpeed() == 0) {
                    run(item.onTick(), player, new HashMap<>(toolkit.items().context(variables, item)), entry.getKey(), content.lot());
                }
            }
        }
        if (!visuals.isEmpty() && visuals.values().removeIf(visual -> visual.until() <= current)) refresh(player);
    }

    private void animate(Player player, AnimationStep step) {
        switch (step) {
            case AnimationStep.Place place -> {
                MenuItem item = template.section(place.item());
                if (item == null) return;
                for (int slot : place.slots()) {
                    animated.put(slot, item);
                    place(player, slot, item);
                }
            }
            case AnimationStep.Clear clear -> {
                for (int slot : clear.slots()) {
                    animated.remove(slot);
                    placed.remove(slot);
                    if (inBounds(slot)) inventory.setItem(slot, null);
                }
            }
            case AnimationStep.Sound sound -> Sounds.play(player, toolkit.text().apply(sound.sound(), player, variables));
        }
    }

    public void showVisual(MenuItem item, int durationTicks, Player player) {
        int slot = lastClickSlot;
        if (inventory == null || !inBounds(slot)) return;
        ItemStack stack = toolkit.items().build(item, player, variables);
        visuals.put(slot, new VisualSlot(stack, tick + durationTicks));
        inventory.setItem(slot, stack);
    }

    public void click(Player player, int slot, ClickType type) {
        if (inventory == null || !inBounds(slot)) return;
        long now = System.currentTimeMillis();
        if (now - lastClick < CLICK_INTERVAL) return;
        lastClick = now;
        lastActivity = now;
        lastClickSlot = slot;
        if (visuals.containsKey(slot)) return;
        LotSlot lotSlot = lotSlots.get(slot);
        if (lotSlot != null) {
            AuctionLot lot = lotSlot.lot();
            if (!toolkit.lots().exists(lot) || (template.kind() == MenuKind.HOME && !lot.isActive(now))) {
                toolkit.messenger().send(player, OUTDATED);
                refresh(player);
                return;
            }
            Map<String, Object> context = new HashMap<>(toolkit.items().context(variables, lotSlot.section()));
            toolkit.lotVariables().put(lot, context);
            run(lotSlot.section().action(type), player, context, slot, lot);
            return;
        }
        MenuItem item = toolkit.items().resolve(placed.get(slot), player, variables);
        if (item == null) return;
        Map<String, Object> context = new HashMap<>(toolkit.items().context(variables, item));
        AuctionLot lot = content.lot();
        if (lot != null) toolkit.lotVariables().put(lot, context);
        run(item.action(type), player, context, slot, lot);
    }

    private void run(Action action, Player player, Map<String, Object> context, int slot, AuctionLot lot) {
        if (action == Action.NONE) return;
        toolkit.actions().execute(action, new ActionContext(this, player, context, slot, lot));
    }

    public void parameter(String key, Object value) {
        args.put(key, value);
    }

    public void hideVisual(int slot) {
        visuals.remove(slot);
    }

    public void deactivate(Player player, boolean death) {
        if (!active) return;
        active = false;
        if (player != null) content.close(player, death);
    }

    private final class Canvas implements MenuCanvas {

        private Player player;

        @Override
        public int size() {
            return inventory.getSize();
        }

        @Override
        public void item(int slot, MenuItem item) {
            if (!inBounds(slot) || item == null) return;
            MenuItem resolved = toolkit.items().resolve(item, player, variables);
            if (resolved == null) return;
            inventory.setItem(slot, toolkit.items().build(resolved, player, variables));
            placed.put(slot, item);
        }

        @Override
        public void lot(int slot, AuctionLot lot, MenuItem section) {
            if (!inBounds(slot)) return;
            inventory.setItem(slot, lotStack(lot, section));
            if (section != null) lotSlots.put(slot, new LotSlot(lot, section));
        }

        @Override
        public void preview(int slot, AuctionLot lot, MenuItem section) {
            if (!inBounds(slot)) return;
            inventory.setItem(slot, lotStack(lot, section));
            if (section != null) placed.put(slot, section);
        }

        private ItemStack lotStack(AuctionLot lot, MenuItem section) {
            if (section == null) return lot.item();
            Map<String, Object> context = new HashMap<>(variables);
            toolkit.lotVariables().put(lot, context);
            return toolkit.items().decorateLot(lot.item(), section, player, context);
        }

        @Override
        public void raw(int slot, ItemStack stack) {
            if (inBounds(slot)) inventory.setItem(slot, stack);
        }

        @Override
        public Inventory inventory() {
            return inventory;
        }
    }
}
