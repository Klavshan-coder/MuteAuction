package mutestudio.mutestudio.menu.render;

import mutestudio.mutestudio.menu.template.MenuItem;
import mutestudio.mutestudio.text.Components;
import mutestudio.mutestudio.text.TextRenderer;
import mutestudio.mutestudio.util.ConditionParser;
import mutestudio.mutestudio.util.MathParser;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ItemRenderer {

    private static final int MAX_AMOUNT = 99;

    private final TextRenderer text;

    public ItemRenderer(TextRenderer text) {
        this.text = text;
    }

    public Map<String, Object> context(Map<String, Object> variables, MenuItem item) {
        if (item.args().isEmpty()) return variables;
        Map<String, Object> out = new HashMap<>(variables);
        out.putAll(item.args());
        return out;
    }

    public boolean test(String condition, Player player, Map<String, ?> context) {
        return ConditionParser.test(text.apply(condition, player, context), player);
    }

    public MenuItem resolve(MenuItem item, Player player, Map<String, Object> variables) {
        if (item == null) return null;
        for (MenuItem variant : item.variants()) {
            if (visible(variant, player, context(variables, variant))) return variant;
        }
        return visible(item, player, context(variables, item)) ? item : null;
    }

    private boolean visible(MenuItem item, Player player, Map<String, Object> context) {
        for (String condition : item.viewConditions()) {
            if (!test(condition, player, context)) return false;
        }
        return true;
    }

    public ItemStack build(MenuItem item, Player player, Map<String, Object> variables) {
        Map<String, Object> context = context(variables, item);
        String materialName = item.material() == null ? "stone" : text.apply(item.material(), player, context).trim();
        Material material = Material.matchMaterial(materialName);
        if (material == null || material.isAir()) material = Material.STONE;
        int amount = 1;
        if (item.amount() != null) {
            double value = MathParser.eval(text.apply(item.amount(), player, context));
            if (!Double.isNaN(value)) amount = (int) Math.max(1, Math.min(MAX_AMOUNT, value));
        }
        ItemStack stack = new ItemStack(material, amount);
        decorate(stack, item, player, context, true, List.of());
        return stack;
    }

    public ItemStack decorateLot(ItemStack original, MenuItem section, Player player, Map<String, Object> context) {
        ItemStack stack = original.clone();
        if (section == null) return stack;
        ItemMeta meta = stack.getItemMeta();
        List<Component> lore = meta != null && meta.hasLore() && meta.lore() != null ? meta.lore() : List.of();
        decorate(stack, section, player, context(context, section), false, lore);
        return stack;
    }

    private void decorate(ItemStack stack, MenuItem item, Player player, Map<String, Object> context,
                          boolean includeName, List<Component> originalLore) {
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return;
        if (includeName && item.name() != null) meta.displayName(Components.line(text.apply(item.name(), player, context)));
        if (item.lore() != null) meta.lore(lore(item.lore(), player, context, originalLore));
        if (item.hideTooltip()) meta.setHideTooltip(true);
        if (item.allFlags()) meta.addItemFlags(ItemFlag.values());
        if (item.enchanted() != null && test(item.enchanted(), player, context)) meta.setEnchantmentGlintOverride(true);
        if (includeName && item.modelData() != null) {
            double value = MathParser.eval(text.apply(item.modelData(), player, context));
            if (!Double.isNaN(value)) meta.setCustomModelData((int) value);
        }
        stack.setItemMeta(meta);
    }

    private List<Component> lore(List<String> lines, Player player, Map<String, Object> context, List<Component> original) {
        List<Component> out = new ArrayList<>(lines.size() + original.size());
        for (String line : lines) {
            if (line.trim().equals(MenuItem.ITEM_LORE)) out.addAll(original);
            else out.addAll(Components.lines(text.apply(line, player, context)));
        }
        return out;
    }
}
