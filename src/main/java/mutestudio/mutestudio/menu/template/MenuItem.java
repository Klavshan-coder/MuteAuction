package mutestudio.mutestudio.menu.template;

import mutestudio.mutestudio.menu.action.Action;
import org.bukkit.event.inventory.ClickType;

import java.util.List;
import java.util.Map;

public record MenuItem(String key, List<Integer> slots, String material, String amount, String name, List<String> lore,
                       List<String> viewConditions, List<MenuItem> variants, Map<String, Object> args,
                       Map<ClickType, Action> clicks, Action onClick, int tickSpeed, Action onTick,
                       boolean hideTooltip, boolean allFlags, String enchanted, String modelData) {

    public static final String ITEM_LORE = "{item_lore}";

    public Action action(ClickType type) {
        Action specific = clicks.get(type);
        return specific != null ? specific : onClick;
    }

    public boolean ticking() {
        return tickSpeed > 0 && onTick != Action.NONE;
    }
}
