package mutestudio.mutestudio.menu.action;

import mutestudio.mutestudio.menu.session.MenuSession;
import mutestudio.mutestudio.model.AuctionLot;
import org.bukkit.entity.Player;

import java.util.Map;

public record ActionContext(MenuSession session, Player player, Map<String, Object> variables, int slot, AuctionLot lot) {
}
