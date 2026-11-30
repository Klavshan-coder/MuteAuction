package mutestudio.mutestudio.service;

import mutestudio.mutestudio.cache.TtlCache;
import mutestudio.mutestudio.config.CategoryConfig;
import mutestudio.mutestudio.config.PluginConfig;
import mutestudio.mutestudio.model.AuctionLot;
import mutestudio.mutestudio.model.LotFilter;
import mutestudio.mutestudio.model.LotStatus;
import mutestudio.mutestudio.model.SortOrder;
import mutestudio.mutestudio.repository.LotRepository;
import mutestudio.mutestudio.text.Components;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

public final class LotService {

    private static final Comparator<AuctionLot> NEWEST_FIRST = SortOrder.NEWEST.comparator();

    private final LotRepository repository;
    private final ItemTagService tags;
    private final Supplier<PluginConfig> config;
    private final Supplier<CategoryConfig> categories;
    private final Map<Long, AuctionLot> lots = new ConcurrentHashMap<>();
    private final AtomicLong nextId = new AtomicLong(1);
    private final TtlCache<LotFilter, List<AuctionLot>> queries;
    private final TtlCache<UUID, List<AuctionLot>> storages;
    private final TtlCache<UUID, Integer> activeCounts;
    private final TtlCache<String, double[]> marketPrices;

    public LotService(LotRepository repository, ItemTagService tags, Supplier<PluginConfig> config,
                      Supplier<CategoryConfig> categories) {
        this.repository = repository;
        this.tags = tags;
        this.config = config;
        this.categories = categories;
        PluginConfig.CacheSettings cache = config.get().cache();
        this.queries = new TtlCache<>(cache.ttl(), cache.maxSize());
        this.storages = new TtlCache<>(cache.ttl(), cache.maxPlayers());
        this.activeCounts = new TtlCache<>(cache.ttl(), cache.maxPlayers());
        this.marketPrices = new TtlCache<>(cache.ttl(), cache.maxSize());
    }

    public int load() {
        lots.clear();
        long maxId = 0;
        for (AuctionLot lot : repository.loadAll()) {
            index(lot);
            lots.put(lot.id(), lot);
            maxId = Math.max(maxId, lot.id());
        }
        nextId.set(maxId + 1);
        clearCaches();
        return lots.size();
    }

    public void reload() {
        PluginConfig.CacheSettings cache = config.get().cache();
        queries.configure(cache.ttl(), cache.maxSize());
        storages.configure(cache.ttl(), cache.maxPlayers());
        activeCounts.configure(cache.ttl(), cache.maxPlayers());
        marketPrices.configure(cache.ttl(), cache.maxSize());
        lots.values().forEach(this::index);
        clearCaches();
    }

    private void index(AuctionLot lot) {
        ItemStack item = lot.item();
        ItemMeta meta = item.getItemMeta();
        String name = meta != null && meta.hasDisplayName() ? normalize(Components.plain(meta.displayName())) : "";
        lot.index(tags.compute(item), name);
    }

    public static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    public boolean exists(AuctionLot lot) {
        return lot != null && lots.get(lot.id()) == lot;
    }

    public AuctionLot createListing(UUID seller, String sellerName, ItemStack item, double price, long protection) {
        PluginConfig.Timings timings = config.get().timings();
        AuctionLot lot = AuctionLot.listing(nextId.getAndIncrement(), seller, sellerName, item, price,
                System.currentTimeMillis(), timings.lotDuration(), protection);
        return persistNew(lot);
    }

    public AuctionLot createStored(UUID owner, String ownerName, ItemStack item) {
        return persistNew(AuctionLot.stored(nextId.getAndIncrement(), owner, ownerName, item, System.currentTimeMillis()));
    }

    private AuctionLot persistNew(AuctionLot lot) {
        index(lot);
        if (!repository.saveNow(lot)) return null;
        lots.put(lot.id(), lot);
        changed(lot);
        return lot;
    }

    public void moveToStorage(AuctionLot lot) {
        lot.moveToStorage(System.currentTimeMillis());
        repository.save(lot);
        changed(lot);
    }

    public void relist(AuctionLot lot) {
        lot.relist(System.currentTimeMillis(), config.get().timings().lotDuration());
        repository.save(lot);
        changed(lot);
    }

    public boolean remove(AuctionLot lot) {
        if (!exists(lot) || !repository.deleteNow(lot.id())) return false;
        lots.remove(lot.id(), lot);
        changed(lot);
        return true;
    }

    public boolean restore(AuctionLot lot) {
        if (!repository.saveNow(lot)) return false;
        lots.put(lot.id(), lot);
        changed(lot);
        return true;
    }

    private void changed(AuctionLot lot) {
        queries.invalidateAll();
        storages.invalidate(lot.owner());
        storages.invalidate(lot.seller());
        activeCounts.invalidate(lot.seller());
        marketPrices.invalidate(lot.materialKey());
    }

    public List<AuctionLot> query(LotFilter filter) {
        return queries.get(filter, this::compute);
    }

    private List<AuctionLot> compute(LotFilter filter) {
        long now = System.currentTimeMillis();
        String category = filter.filtered() ? "" : categories.get().filter(filter.category());
        String query = filter.searching() ? normalize(filter.query()) : null;
        List<AuctionLot> out = new ArrayList<>();
        for (AuctionLot lot : lots.values()) {
            if (!lot.isActive(now)) continue;
            if (filter.bySeller() && !lot.seller().equals(filter.seller())) continue;
            if (!category.isEmpty() && !tags.matches(category, lot.tags())) continue;
            if (query != null && !nameMatches(lot, query) && !tags.matchesAny(filter.expressions(), lot.tags())) continue;
            if (filter.maxPrice() > 0 && lot.price() > filter.maxPrice()) continue;
            if (filter.maxUnitPrice() > 0 && lot.unitPrice() > filter.maxUnitPrice()) continue;
            out.add(lot);
        }
        out.sort(filter.sort() == null ? NEWEST_FIRST : filter.sort().comparator());
        return List.copyOf(out);
    }

    private static boolean nameMatches(AuctionLot lot, String query) {
        return !query.isEmpty() && !lot.searchName().isEmpty() && lot.searchName().contains(query);
    }

    public int activeTotal() {
        return query(LotFilter.category(LotFilter.ALL_CATEGORIES, SortOrder.NEWEST)).size();
    }

    public int activeCount(UUID seller) {
        return activeCounts.get(seller, id -> {
            long now = System.currentTimeMillis();
            int count = 0;
            for (AuctionLot lot : lots.values()) {
                if (lot.isActive(now) && lot.seller().equals(id)) count++;
            }
            return count;
        });
    }

    public List<AuctionLot> storage(UUID owner, boolean includeActive) {
        List<AuctionLot> all = storages.get(owner, this::collectStorage);
        return includeActive ? all : all.stream().filter(AuctionLot::isStored).toList();
    }

    private List<AuctionLot> collectStorage(UUID owner) {
        List<AuctionLot> out = new ArrayList<>();
        for (AuctionLot lot : lots.values()) {
            if (lot.isStored() ? lot.owner().equals(owner) : lot.seller().equals(owner)) out.add(lot);
        }
        out.sort(NEWEST_FIRST);
        return List.copyOf(out);
    }

    public List<AuctionLot> resellable(UUID owner) {
        return storage(owner, false).stream().filter(lot -> lot.canResell() && lot.owner().equals(owner)).toList();
    }

    public OptionalDouble marketPrice(String materialKey, AuctionLot exclude) {
        double[] prices = marketPrices.get(materialKey, this::collectPrices);
        if (exclude != null && exclude.isActive() && exclude.materialKey().equals(materialKey)) {
            int index = Arrays.binarySearch(prices, exclude.unitPrice());
            if (index >= 0) {
                double[] without = new double[prices.length - 1];
                System.arraycopy(prices, 0, without, 0, index);
                System.arraycopy(prices, index + 1, without, index, prices.length - index - 1);
                prices = without;
            }
        }
        if (prices.length < config.get().market().minSamples()) return OptionalDouble.empty();
        int n = prices.length;
        return OptionalDouble.of(n % 2 == 1 ? prices[n / 2] : (prices[n / 2 - 1] + prices[n / 2]) / 2.0);
    }

    private double[] collectPrices(String materialKey) {
        long now = System.currentTimeMillis();
        return lots.values().stream()
                .filter(lot -> lot.isActive(now) && lot.materialKey().equals(materialKey))
                .mapToDouble(AuctionLot::unitPrice)
                .sorted()
                .toArray();
    }

    public Optional<AuctionLot> latestBySellerName(String name) {
        return lots.values().stream()
                .filter(lot -> lot.sellerName() != null && lot.sellerName().equalsIgnoreCase(name))
                .max(Comparator.comparingLong(AuctionLot::created));
    }

    public void expire() {
        long now = System.currentTimeMillis();
        long storageExpire = config.get().timings().storageExpire();
        List<AuctionLot> expired = new ArrayList<>();
        for (AuctionLot lot : lots.values()) {
            if (lot.status() == LotStatus.ACTIVE && lot.expires() <= now) {
                lot.moveToStorage(now);
                expired.add(lot);
                changed(lot);
            } else if (lot.isStored() && storageExpire > 0 && lot.expires() + storageExpire <= now) {
                if (lots.remove(lot.id(), lot)) {
                    repository.delete(lot.id());
                    changed(lot);
                }
            }
        }
        if (!expired.isEmpty()) repository.saveAll(expired);
    }

    public void cleanupCaches() {
        queries.cleanup();
        storages.cleanup();
        activeCounts.cleanup();
        marketPrices.cleanup();
    }

    public void clearCaches() {
        queries.invalidateAll();
        storages.invalidateAll();
        activeCounts.invalidateAll();
        marketPrices.invalidateAll();
    }
}
