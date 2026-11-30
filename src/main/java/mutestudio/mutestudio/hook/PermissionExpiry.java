package mutestudio.mutestudio.hook;

import java.util.UUID;

@FunctionalInterface
public interface PermissionExpiry {

    PermissionExpiry NONE = (player, permission) -> 0;

    long remaining(UUID player, String permission);
}
