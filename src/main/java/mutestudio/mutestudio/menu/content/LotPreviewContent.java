package mutestudio.mutestudio.menu.content;

import mutestudio.mutestudio.menu.render.LotVariables;
import mutestudio.mutestudio.menu.session.MenuArguments;
import mutestudio.mutestudio.menu.template.MenuItem;
import mutestudio.mutestudio.menu.template.MenuKind;
import mutestudio.mutestudio.menu.template.MenuTemplate;
import mutestudio.mutestudio.model.AuctionLot;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

public final class LotPreviewContent implements MenuContent {

    private static final String SHOW_ITEM = "show_item";
    private static final String DEFAULT_GLYPH = "default";
    private static final int CONTROL_ROW = 9;

    private final MenuTemplate template;
    private final LotVariables lotVariables;
    private AuctionLot lot;

    public LotPreviewContent(MenuTemplate template, LotVariables lotVariables) {
        this.template = template;
        this.lotVariables = lotVariables;
    }

    @Override
    public void arguments(Map<String, Object> args) {
        if (args.get(MenuArguments.LOT) instanceof AuctionLot requested) lot = requested;
    }

    @Override
    public AuctionLot lot() {
        return lot;
    }

    @Override
    public void variables(Player viewer, Map<String, Object> out) {
        if (lot == null) return;
        lotVariables.put(lot, out);
        String glyph = template.containerGlyphs().get(lot.materialKey());
        if (glyph == null) glyph = template.containerGlyphs().getOrDefault(DEFAULT_GLYPH, "");
        out.put("container_glyph", glyph);
    }

    @Override
    public void fill(Player viewer, MenuCanvas canvas) {
        if (lot == null) return;
        if (template.kind() == MenuKind.CONTAINER_VIEW) {
            List<ItemStack> contents = contents(lot.item());
            int limit = Math.max(0, canvas.size() - CONTROL_ROW);
            for (int i = 0; i < contents.size() && i < limit; i++) {
                ItemStack stack = contents.get(i);
                if (stack != null && !stack.getType().isAir()) canvas.raw(i, stack.clone());
            }
            return;
        }
        MenuItem show = template.section(SHOW_ITEM);
        if (show == null) return;
        for (int slot : show.slots()) canvas.preview(slot, lot, show);
    }

    private static List<ItemStack> contents(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof BlockStateMeta state && state.hasBlockState() && state.getBlockState() instanceof ShulkerBox box) {
            return Arrays.asList(box.getInventory().getContents());
        }
        if (meta instanceof BundleMeta bundle) return bundle.getItems();
        return List.of();
    }
}
