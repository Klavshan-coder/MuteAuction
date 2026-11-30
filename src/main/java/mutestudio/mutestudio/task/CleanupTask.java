package mutestudio.mutestudio.task;

import mutestudio.mutestudio.menu.MenuService;
import mutestudio.mutestudio.service.AccessService;
import mutestudio.mutestudio.service.ItemTagService;
import mutestudio.mutestudio.service.ListingService;
import mutestudio.mutestudio.service.LotService;

public final class CleanupTask implements Runnable {

    private final LotService lots;
    private final MenuService menus;
    private final AccessService access;
    private final ListingService listings;
    private final ItemTagService tags;

    public CleanupTask(LotService lots, MenuService menus, AccessService access, ListingService listings, ItemTagService tags) {
        this.lots = lots;
        this.menus = menus;
        this.access = access;
        this.listings = listings;
        this.tags = tags;
    }

    @Override
    public void run() {
        lots.expire();
        lots.cleanupCaches();
        menus.expireIdle();
        access.cleanup();
        listings.cleanup();
        tags.cleanupCache();
    }
}
