package mutestudio.mutestudio.menu.template;

import java.util.Locale;

public enum MenuKind {

    DEFAULT,
    HOME,
    VAULT,
    CONFIRM,
    CONTAINER_VIEW,
    SELL_GUI;

    public static MenuKind fromProvider(String provider) {
        if (provider == null) return DEFAULT;
        int colon = provider.indexOf(':');
        String name = (colon >= 0 ? provider.substring(colon + 1) : provider).toUpperCase(Locale.ROOT);
        for (MenuKind kind : values()) {
            if (kind.name().equals(name)) return kind;
        }
        return DEFAULT;
    }
}
