package mutestudio.mutestudio.text;

import mutestudio.mutestudio.config.LangConfig;

import java.util.function.Supplier;

public final class DurationFormatter {

    private static final long YEAR = 31_536_000;
    private static final long MONTH = 2_592_000;
    private static final long DAY = 86_400;
    private static final long HOUR = 3600;
    private static final long MINUTE = 60;

    private final Supplier<LangConfig> lang;

    public DurationFormatter(Supplier<LangConfig> lang) {
        this.lang = lang;
    }

    public String format(long millis) {
        long seconds = Math.max(0, millis) / 1000;
        long years = seconds / YEAR;
        seconds %= YEAR;
        long months = seconds / MONTH;
        seconds %= MONTH;
        long days = seconds / DAY;
        seconds %= DAY;
        long hours = seconds / HOUR;
        seconds %= HOUR;
        long minutes = seconds / MINUTE;
        seconds %= MINUTE;
        LangConfig l = lang.get();
        if (years > 0) return months > 0 ? fill(l.get("time.format.years.months"), years, months) : fill(l.get("time.format.years"), years);
        if (months > 0) return days > 0 ? fill(l.get("time.format.months.days"), months, days) : fill(l.get("time.format.months"), months);
        if (days > 0) return hours > 0 ? fill(l.get("time.format.days.hours"), days, hours) : fill(l.get("time.format.days"), days);
        if (hours > 0) {
            if (minutes > 0 && seconds > 0) return fill(l.get("time.format.hours.minutes.seconds"), hours, minutes, seconds);
            if (minutes > 0) return fill(l.get("time.format.hours.minutes"), hours, minutes);
            return fill(l.get("time.format.hours"), hours);
        }
        if (minutes > 0) return seconds > 0 ? fill(l.get("time.format.minutes.seconds"), minutes, seconds) : fill(l.get("time.format.minutes"), minutes);
        return fill(l.get("time.format.seconds"), seconds);
    }

    private static String fill(String pattern, long... values) {
        StringBuilder out = new StringBuilder(pattern);
        for (long value : values) {
            int index = out.indexOf("{}");
            if (index < 0) break;
            out.replace(index, index + 2, String.valueOf(value));
        }
        return out.toString();
    }
}
