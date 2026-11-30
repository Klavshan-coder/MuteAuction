package mutestudio.mutestudio.menu;

import java.util.UUID;

public interface MenuFeedback {

    void refresh(UUID player);

    void visual(UUID player, String id);
}
