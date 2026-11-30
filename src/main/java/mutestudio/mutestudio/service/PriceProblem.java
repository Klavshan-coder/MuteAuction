package mutestudio.mutestudio.service;

import java.util.Map;

public record PriceProblem(String messageKey, Map<String, Object> placeholders) {
}
