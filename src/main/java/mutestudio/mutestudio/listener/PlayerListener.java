package mutestudio.mutestudio.listener;

import mutestudio.mutestudio.menu.MenuService;
import mutestudio.mutestudio.resourcepack.ResourcePackService;
import mutestudio.mutestudio.service.AccessService;
import mutestudio.mutestudio.service.ListingService;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class PlayerListener implements Listener {

    private final MenuService menus;
    private final AccessService access;
    private final ListingService listings;
    private final ResourcePackService resourcePack;

    public PlayerListener(MenuService menus, AccessService access, ListingService listings, ResourcePackService resourcePack) {
        this.menus = menus;
        this.access = access;
        this.listings = listings;
        this.resourcePack = resourcePack;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        menus.quit(player);
        access.joined(player.getUniqueId());
        resourcePack.sendLater(player);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent event) {
        menus.death(event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        menus.quit(player);
        access.quit(player.getUniqueId());
        listings.forget(player.getUniqueId());
    }
}
