package mutestudio.mutestudio.menu.content;

import mutestudio.mutestudio.config.ConfigSnapshot;
import mutestudio.mutestudio.menu.render.TitleLayout;
import mutestudio.mutestudio.menu.session.MenuArguments;
import mutestudio.mutestudio.menu.template.MenuItem;
import mutestudio.mutestudio.menu.template.MenuKind;
import mutestudio.mutestudio.menu.template.MenuTemplate;
import mutestudio.mutestudio.menu.template.TitleSettings;
import mutestudio.mutestudio.model.AuctionLot;
import mutestudio.mutestudio.model.LotFilter;
import mutestudio.mutestudio.model.SortOrder;
import mutestudio.mutestudio.service.ItemTagService;
import mutestudio.mutestudio.service.LotService;
import mutestudio.mutestudio.util.Format;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public final class LotListContent implements MenuContent, Paged {

    private static final String VAULT_SECTION = "vault_lot";
    private static final String OWNED_SECTION = "owned";
    private static final String CONTAINER_SECTION = "container";
    private static final String MANY_SECTION = "many";
    private static final String ONE_SECTION = "one";

    private final MenuTemplate template;
    private final LotService lots;
    private final Supplier<ConfigSnapshot> config;
    private final TitleLayout titles;
    private LotFilter filter = LotFilter.category(LotFilter.ALL_CATEGORIES, SortOrder.NEWEST);
    private String label;
    private int sortIndex;
    private int page;
    private List<AuctionLot> visible = List.of();

    public LotListContent(MenuTemplate template, LotService lots, Supplier<ConfigSnapshot> config, TitleLayout titles) {
        this.template = template;
        this.lots = lots;
        this.config = config;
        this.titles = titles;
        this.filter = filter.withSort(sort());
    }

    private SortOrder sort() {
        List<SortOrder> sorting = config.get().config().sorting();
        return sorting.get(Math.floorMod(sortIndex, sorting.size()));
    }

    @Override
    public void arguments(Map<String, Object> args) {
        if (args.get(MenuArguments.FILTER) instanceof LotFilter requested) {
            filter = requested.withSort(sort());
            Object text = args.get(MenuArguments.LABEL);
            label = text == null ? null : String.valueOf(text);
            page = 0;
        } else if (args.containsKey(MenuArguments.CATEGORY)) {
            filter = LotFilter.category(config.get().categories().resolve(String.valueOf(args.get(MenuArguments.CATEGORY))), sort());
            label = null;
            page = 0;
        }
    }

    @Override
    public void update(Player viewer) {
        visible = template.kind() == MenuKind.VAULT
                ? lots.storage(viewer.getUniqueId(), template.vaultIncludesActive())
                : lots.query(filter);
    }

    private int perPage() {
        return Math.max(1, template.area().size());
    }

    private int maxPage() {
        return Math.max(1, (visible.size() + perPage() - 1) / perPage());
    }

    @Override
    public boolean previousPage() {
        if (page <= 0) return false;
        page--;
        return true;
    }

    @Override
    public boolean nextPage() {
        if (page + 1 >= maxPage()) return false;
        page++;
        return true;
    }

    @Override
    public void nextSort() {
        sortIndex++;
        filter = filter.withSort(sort());
        page = 0;
    }

    @Override
    public void variables(Player viewer, Map<String, Object> out) {
        int max = maxPage();
        page = Math.max(0, Math.min(page, max - 1));
        ConfigSnapshot snapshot = config.get();
        out.put("current_page", page + 1);
        out.put("max_page", max);
        out.put("has_next_page", String.valueOf(page + 1 < max));
        out.put("category", filter.category());
        out.put("sorting", filter.sort().id());
        out.put("searching", String.valueOf(filter.searching()));
        if (template.kind() == MenuKind.HOME) {
            TitleSettings settings = template.titleSettings();
            String title;
            String input = "";
            if (filter.searching()) {
                title = snapshot.lang().get("categories.search.title");
                input = titles.line(settings, settings.searchLine(), Format.safe(label != null ? label : filter.query()));
            } else if (filter.bySeller()) {
                title = "";
                input = titles.line(settings, settings.playerLotsLine(), label == null ? "?" : label);
            } else {
                title = snapshot.lang().get("categories." + filter.category() + ".title");
            }
            out.put("current_category_title", title);
            out.put("search_input", input);
            out.put("category_glyph", snapshot.categories().glyph(filter));
            out.put("title_caption", filter.filtered() ? settings.searchCaption() : settings.caption());
        }
        titles.align(template, viewer, out, (page + 1) + "/" + max);
    }

    @Override
    public void fill(Player viewer, MenuCanvas canvas) {
        List<Integer> area = template.area();
        int from = page * perPage();
        for (int i = 0; i < area.size() && from + i < visible.size(); i++) {
            AuctionLot lot = visible.get(from + i);
            canvas.lot(area.get(i), lot, section(viewer, lot));
        }
    }

    private MenuItem section(Player viewer, AuctionLot lot) {
        if (template.kind() == MenuKind.VAULT) return template.section(VAULT_SECTION);
        MenuItem owned = template.section(OWNED_SECTION);
        if (owned != null && lot.seller().equals(viewer.getUniqueId())) return owned;
        MenuItem container = template.section(CONTAINER_SECTION);
        if (container != null && lot.hasTag(ItemTagService.CONTAINER)) return container;
        MenuItem many = template.section(MANY_SECTION);
        if (many != null && lot.amount() > 1) return many;
        return template.section(ONE_SECTION);
    }
}
