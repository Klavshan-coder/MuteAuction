package mutestudio.mutestudio.text;

import java.util.HashMap;
import java.util.Map;

public final class Placeholders {

    private Placeholders() {
    }

    public static Map<String, Object> of(Object... pairs) {
        Map<String, Object> out = new HashMap<>(pairs.length);
        for (int i = 0; i + 1 < pairs.length; i += 2) out.put(String.valueOf(pairs[i]), pairs[i + 1]);
        return out;
    }
}
