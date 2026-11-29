package com.artillexstudios.axcalendar.utils;

import com.artillexstudios.axcalendar.AxCalendar;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Month;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;

import static com.artillexstudios.axcalendar.AxCalendar.CONFIG;

public class CalendarUtils {
    private static volatile ZoneId zoneId = ZoneId.systemDefault();
    private static volatile int offset;
    private static volatile Month fixedMonth;

    public static void reload() {
        final String timezone = CONFIG.getString("timezone", "");
        ZoneId configuredZone = ZoneId.systemDefault();
        if (timezone != null && !timezone.isBlank()) {
            try {
                configuredZone = ZoneId.of(timezone);
            } catch (DateTimeException exception) {
                AxCalendar.getInstance().getLogger().warning("Invalid timezone '" + timezone + "' in config.yml, using the server default");
            }
        }
        zoneId = configuredZone;
        offset = CONFIG.getInt("timezone-offset", 0);
        fixedMonth = parseMonth(CONFIG.getString("month", "DECEMBER"));
    }

    @Nullable
    private static Month parseMonth(@Nullable String month) {
        if (month == null || month.isBlank() || month.equalsIgnoreCase("AUTO")) return null;
        try {
            return Month.valueOf(month.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            AxCalendar.getInstance().getLogger().warning("Invalid month '" + month + "' in config.yml, using AUTO");
            return null;
        }
    }

    public static int getDayOfMonth() {
        return getZonedDateTime().getDayOfMonth();
    }

    @NotNull
    public static ZonedDateTime getZonedDateTime() {
        return ZonedDateTime.now(Clock.system(zoneId)).plusHours(offset);
    }

    @NotNull
    private static YearMonth activeMonth(@NotNull ZonedDateTime now) {
        final Month month = fixedMonth;
        return month == null ? YearMonth.from(now) : YearMonth.of(now.getYear(), month);
    }

    public static boolean isSameMonth() {
        final Month month = fixedMonth;
        return month == null || getZonedDateTime().getMonth() == month;
    }

    @NotNull
    public static String getPeriod() {
        return activeMonth(getZonedDateTime()).toString();
    }

    public static long getMilisUntilDay(int day) {
        final ZonedDateTime now = getZonedDateTime();
        final YearMonth month = activeMonth(now);
        if (day < 1 || day > month.lengthOfMonth()) return -1;
        final ZonedDateTime start = month.atDay(day).atStartOfDay(now.getZone());
        return Duration.between(now, start).toMillis();
    }
}
