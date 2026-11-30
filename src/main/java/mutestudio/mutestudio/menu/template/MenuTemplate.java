package mutestudio.mutestudio.menu.template;

import mutestudio.mutestudio.menu.action.Action;

import java.util.List;
import java.util.Map;

public record MenuTemplate(String id, MenuKind kind, int size, String title, Map<String, Object> args,
                           Map<String, MenuItem> items, Map<String, MenuItem> sections,
                           Map<Long, List<AnimationStep>> animation, List<Integer> area, Action onOpen,
                           TitleSettings titleSettings, Map<String, String> containerGlyphs, String sizeGlyphs,
                           boolean vaultIncludesActive, boolean ticking) {

    public MenuItem section(String key) {
        MenuItem item = items.get(key);
        return item != null ? item : sections.get(key);
    }

    public boolean animated() {
        return !animation.isEmpty();
    }

    public boolean needsTick() {
        return ticking || animated();
    }
}
