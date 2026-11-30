package mutestudio.mutestudio.menu.render;

import mutestudio.mutestudio.menu.template.MenuTemplate;
import mutestudio.mutestudio.menu.template.TitleSettings;
import mutestudio.mutestudio.resourcepack.FontMetrics;
import mutestudio.mutestudio.text.Components;
import mutestudio.mutestudio.text.TextRenderer;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.function.Supplier;

public final class TitleLayout {

    private static final int TITLE_ORIGIN = 8;
    private static final String SEARCH_INPUT_KEY = "search_input";
    private static final String PAGE_OFFSET_KEY = "page_offset";

    private final TextRenderer text;
    private final Supplier<FontMetrics> metrics;

    public TitleLayout(TextRenderer text, Supplier<FontMetrics> metrics) {
        this.text = text;
        this.metrics = metrics;
    }

    public String line(TitleSettings settings, String template, String input) {
        return template.replace(TitleSettings.INPUT, fit(settings, template, input));
    }

    private String fit(TitleSettings settings, String template, String input) {
        FontMetrics fonts = metrics.get();
        if (settings.searchMaxWidth() <= 0 || !fonts.loaded()) return input;
        int end = 0;
        int i = 0;
        while (i < input.length()) {
            int next = i + Character.charCount(input.codePointAt(i));
            String candidate = Components.legacyToMini(template.replace(TitleSettings.INPUT, input.substring(0, next)));
            if (fonts.width(candidate) - 1 > settings.searchMaxWidth()) break;
            end = next;
            i = next;
        }
        return input.substring(0, end);
    }

    public void align(MenuTemplate template, Player player, Map<String, Object> variables, String page) {
        variables.put(PAGE_OFFSET_KEY, "");
        TitleSettings settings = template.titleSettings();
        FontMetrics fonts = metrics.get();
        if (!settings.aligned() || !fonts.loaded()) return;
        String title = template.title();
        int center = settings.center();
        int inputIndex = title.indexOf(TitleSettings.SEARCH_INPUT);
        Object input = variables.get(SEARCH_INPUT_KEY);
        if (inputIndex >= 0 && input != null && !String.valueOf(input).isEmpty()) {
            String line = String.valueOf(input);
            double cursor = measure(title.substring(0, inputIndex), player, variables);
            double width = fonts.width(Components.legacyToMini(text.apply(line, player, variables)));
            variables.put(SEARCH_INPUT_KEY, FontMetrics.space((int) Math.round(center - (width - 1) / 2.0 - cursor)) + line);
        }
        int pageIndex = title.indexOf(TitleSettings.PAGE_OFFSET);
        if (pageIndex >= 0) {
            double cursor = measure(title.substring(0, pageIndex), player, variables);
            double width = fonts.width("<font:" + settings.pageFont() + ">" + page);
            variables.put(PAGE_OFFSET_KEY, FontMetrics.space((int) Math.round(center - (width - 1) / 2.0 - cursor)));
        }
    }

    private double measure(String prefix, Player player, Map<String, Object> variables) {
        return TITLE_ORIGIN + metrics.get().width(Components.legacyToMini(text.apply(prefix, player, variables)));
    }
}
