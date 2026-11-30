package mutestudio.mutestudio.menu.content;

import mutestudio.mutestudio.model.AuctionLot;
import org.bukkit.entity.Player;

import java.util.Map;

public interface MenuContent {

    MenuContent STATIC = (viewer, variables) -> {
    };

    void variables(Player viewer, Map<String, Object> variables);

    default void arguments(Map<String, Object> args) {
    }

    default void update(Player viewer) {
    }

    default void prepare(Player viewer) {
    }

    default void fill(Player viewer, MenuCanvas canvas) {
    }

    default boolean editable(int slot) {
        return false;
    }

    default boolean holdsItems() {
        return false;
    }

    default AuctionLot lot() {
        return null;
    }

    default void close(Player viewer, boolean death) {
    }
}
