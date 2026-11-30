package mutestudio.mutestudio.model;

import java.util.List;
import java.util.UUID;

public record LotFilter(String category, SortOrder sort, String query, List<String> expressions,
                        UUID seller, double maxPrice, double maxUnitPrice) {

    public static final String ALL_CATEGORIES = "any";

    public LotFilter {
        expressions = expressions == null ? List.of() : List.copyOf(expressions);
    }

    public static LotFilter category(String category, SortOrder sort) {
        return new LotFilter(category, sort, null, List.of(), null, -1, -1);
    }

    public static LotFilter search(String query, List<String> expressions, SortOrder sort, double maxPrice, double maxUnitPrice) {
        return new LotFilter(ALL_CATEGORIES, sort, query, expressions, null, maxPrice, maxUnitPrice);
    }

    public static LotFilter seller(UUID seller, SortOrder sort) {
        return new LotFilter(ALL_CATEGORIES, sort, null, List.of(), seller, -1, -1);
    }

    public LotFilter withSort(SortOrder value) {
        return new LotFilter(category, value, query, expressions, seller, maxPrice, maxUnitPrice);
    }

    public boolean searching() {
        return query != null;
    }

    public boolean bySeller() {
        return seller != null;
    }

    public boolean filtered() {
        return searching() || bySeller();
    }
}
