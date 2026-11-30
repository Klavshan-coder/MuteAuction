package mutestudio.mutestudio.menu.template;

import java.io.File;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

public final class MenuRegistry {

    private final Map<String, MenuTemplate> templates;

    private MenuRegistry(Map<String, MenuTemplate> templates) {
        this.templates = templates;
    }

    public static MenuRegistry load(File folder, Logger logger) {
        Map<String, MenuTemplate> templates = new HashMap<>();
        scan(folder, templates, logger);
        return new MenuRegistry(Map.copyOf(templates));
    }

    private static void scan(File folder, Map<String, MenuTemplate> out, Logger logger) {
        File[] files = folder.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.isDirectory()) {
                scan(file, out, logger);
            } else if (file.getName().toLowerCase(Locale.ROOT).endsWith(".yml")) {
                try {
                    MenuTemplate template = MenuParser.load(file);
                    if (template != null && out.putIfAbsent(template.id(), template) != null) {
                        logger.warning("Повторяющийся id меню " + template.id() + " в " + file.getName() + ", файл пропущен.");
                    }
                } catch (RuntimeException e) {
                    logger.warning("Меню " + file.getName() + " не загружено: " + e.getMessage());
                }
            }
        }
    }

    public MenuTemplate get(String id) {
        return templates.get(MenuParser.normalizeId(id));
    }

    public int size() {
        return templates.size();
    }
}
