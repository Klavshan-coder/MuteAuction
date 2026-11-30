package mutestudio.mutestudio.config;

import mutestudio.mutestudio.menu.template.MenuRegistry;

public record ConfigSnapshot(PluginConfig config, MessageConfig messages, LangConfig lang, CategoryConfig categories,
                             TagRules tags, MenuRegistry menus) {
}
