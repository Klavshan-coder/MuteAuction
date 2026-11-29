package mutestudio.mutestudio.listener;

import mutestudio.mutestudio.MuteAuction;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class PlayerListener implements Listener {

    private final MuteAuction pl;
    private final MenuListener menus;

    public PlayerListener(MuteAuction pl, MenuListener menus) {
        this.pl = pl;
        this.menus = menus;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        pl.auction().joined(e.getPlayer());
        pl.resourcePack().sendLater(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent e) {
        pl.menus().death(e.getEntity());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        pl.menus().quit(p);
        pl.auction().quit(p);
        menus.forget(p.getUniqueId());
    }
}
