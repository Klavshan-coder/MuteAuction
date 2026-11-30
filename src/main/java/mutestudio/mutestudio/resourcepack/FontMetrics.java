package mutestudio.mutestudio.resourcepack;

import mutestudio.mutestudio.util.JsonReader;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class FontMetrics {

    private static final String SPACE_FONT = "minecraft:auction_space";
    private static final int SPACE_ZERO = 0xD0000;

    private static final double UNKNOWN_ADVANCE = 6;
    private static final String DEFAULT_FONT = "minecraft:default";

    public static final FontMetrics EMPTY = new FontMetrics(Map.of());

    private final Map<String, Map<Integer, Double>> fonts;

    private FontMetrics(Map<String, Map<Integer, Double>> fonts) {
        this.fonts = fonts;
    }

    public static String space(int pixels) {
        int offset = Math.max(-1024, Math.min(1024, pixels));
        if (offset == 0) return "";
        return "<font:" + SPACE_FONT + ">" + new String(Character.toChars(SPACE_ZERO + offset)) + "</font>";
    }

    public boolean loaded() {
        return !fonts.isEmpty();
    }

    public static FontMetrics load(File zip, Logger log) {
        if (zip == null || !zip.isFile()) return EMPTY;
        Map<String, Map<Integer, Double>> fonts = new HashMap<>();
        try (ZipFile z = new ZipFile(zip)) {
            var entries = z.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String name = e.getName();
                if (!name.startsWith("assets/") || !name.endsWith(".json") || !name.contains("/font/")) continue;
                String[] parts = name.split("/");
                if (parts.length < 4) continue;
                String font = parts[1] + ":" + name.substring(name.indexOf("/font/") + 6, name.length() - 5);
                try {
                    Map<Integer, Double> map = parseFont(z, readText(z, e));
                    if (!map.isEmpty()) fonts.put(font, Map.copyOf(map));
                } catch (IOException | RuntimeException ex) {
                    log.warning("Шрифт " + name + " не прочитан: " + ex.getMessage());
                }
            }
        } catch (IOException ex) {
            log.warning("Не удалось прочитать шрифты из ресурспака: " + ex.getMessage());
            return EMPTY;
        }
        return new FontMetrics(Map.copyOf(fonts));
    }

    private static String readText(ZipFile z, ZipEntry e) throws IOException {
        try (InputStream in = z.getInputStream(e)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<Integer, Double> parseFont(ZipFile z, String json) throws IOException {
        Map<Integer, Double> out = new HashMap<>();
        Object root = JsonReader.parse(json);
        if (!(root instanceof Map<?, ?> rm)) return out;
        Object providers = rm.get("providers");
        if (!(providers instanceof List<?> list)) return out;
        for (Object o : list) {
            if (!(o instanceof Map<?, ?> p)) continue;
            String type = String.valueOf(p.get("type")).replace("minecraft:", "");
            if (type.equals("space")) {
                Object adv = p.get("advances");
                if (adv instanceof Map<?, ?> am) {
                    for (Map.Entry<?, ?> a : am.entrySet()) {
                        String ch = String.valueOf(a.getKey());
                        if (ch.isEmpty() || !(a.getValue() instanceof Number n)) continue;
                        out.putIfAbsent(ch.codePointAt(0), n.doubleValue());
                    }
                }
            } else if (type.equals("bitmap")) {
                bitmap(z, (Map<String, Object>) p, out);
            }
        }
        return out;
    }

    private static void bitmap(ZipFile z, Map<String, Object> p, Map<Integer, Double> out) throws IOException {
        Object charsObj = p.get("chars");
        if (!(charsObj instanceof List<?> rows) || rows.isEmpty()) return;
        String file = String.valueOf(p.get("file"));
        String ns = "minecraft";
        int colon = file.indexOf(':');
        if (colon >= 0) {
            ns = file.substring(0, colon);
            file = file.substring(colon + 1);
        }
        ZipEntry e = z.getEntry("assets/" + ns + "/textures/" + file);
        if (e == null) return;
        BufferedImage img;
        try (InputStream in = z.getInputStream(e)) {
            img = ImageIO.read(in);
        }
        if (img == null) return;
        int[][] grid = new int[rows.size()][];
        for (int r = 0; r < rows.size(); r++) grid[r] = String.valueOf(rows.get(r)).codePoints().toArray();
        int cols = grid[0].length;
        if (cols == 0) return;
        int cellW = img.getWidth() / cols;
        int cellH = img.getHeight() / grid.length;
        int height = p.get("height") instanceof Number n ? n.intValue() : 8;
        float scale = (float) height / (float) cellH;
        for (int r = 0; r < grid.length; r++) {
            for (int c = 0; c < grid[r].length; c++) {
                int cp = grid[r][c];
                if (cp == 0 || out.containsKey(cp)) continue;
                int actual = actualWidth(img, c * cellW, r * cellH, cellW, cellH);
                int advance = (int) (0.5 + (double) ((float) actual * scale)) + 1;
                out.put(cp, (double) advance);
            }
        }
    }

    private static int actualWidth(BufferedImage img, int x0, int y0, int w, int h) {
        for (int x = w - 1; x >= 0; x--) {
            for (int y = 0; y < h; y++) {
                int px = x0 + x, py = y0 + y;
                if (px >= img.getWidth() || py >= img.getHeight()) continue;
                if (((img.getRGB(px, py) >>> 24) & 0xFF) != 0) return x + 1;
            }
        }
        return 0;
    }

    public double width(String mini) {
        double x = 0;
        Deque<String> stack = new ArrayDeque<>();
        stack.push(DEFAULT_FONT);
        int i = 0;
        while (i < mini.length()) {
            char c = mini.charAt(i);
            if (c == '\\' && i + 1 < mini.length() && mini.charAt(i + 1) == '<') {
                x += advance(stack.peek(), '<');
                i += 2;
                continue;
            }
            if (c == '<') {
                int end = mini.indexOf('>', i);
                if (end > 0) {
                    String tag = mini.substring(i + 1, end);
                    if (tag.startsWith("font:")) {
                        String f = tag.substring(5);
                        stack.push(f.contains(":") ? f : "minecraft:" + f);
                    } else if (tag.equals("/font") && stack.size() > 1) {
                        stack.pop();
                    } else if (tag.equals("reset")) {
                        while (stack.size() > 1) stack.pop();
                    }
                    i = end + 1;
                    continue;
                }
            }
            int cp = mini.codePointAt(i);
            x += advance(stack.peek(), cp);
            i += Character.charCount(cp);
        }
        return x;
    }

    private double advance(String font, int cp) {
        Map<Integer, Double> f = fonts.get(font);
        if (f != null) {
            Double v = f.get(cp);
            if (v != null) return v;
        }
        return UNKNOWN_ADVANCE;
    }
}
