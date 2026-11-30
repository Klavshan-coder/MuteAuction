package mutestudio.mutestudio.model;

import java.util.Comparator;
import java.util.Locale;

public enum SortOrder {

    NEWEST(Comparator.comparingLong(AuctionLot::created).reversed()),
    OLDEST(Comparator.comparingLong(AuctionLot::created)),
    CHEAPER(Comparator.comparingDouble(AuctionLot::price).thenComparingDouble(AuctionLot::unitPrice)),
    EXPENSIVE(Comparator.comparingDouble(AuctionLot::price).reversed());

    private final Comparator<AuctionLot> comparator;

    SortOrder(Comparator<AuctionLot> comparator) {
        this.comparator = comparator;
    }

    public Comparator<AuctionLot> comparator() {
        return comparator;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static SortOrder parse(String value) {
        if (value == null) return null;
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
