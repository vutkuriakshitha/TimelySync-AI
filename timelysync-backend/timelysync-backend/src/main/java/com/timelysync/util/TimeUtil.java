package com.timelysync.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * All dates in MongoDB are stored as UTC (see LenientLocalDateTimeDeserializer and
 * JacksonConfig). Comparisons must therefore use "now" in UTC too, otherwise a
 * server running in another time zone (for example a laptop in IST, UTC+5:30)
 * gets hours-until-due, on-time checks and overdue counts wrong.
 */
public final class TimeUtil {

    private TimeUtil() {}

    public static LocalDateTime nowUtc() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    public static LocalDate todayUtc() {
        return LocalDate.now(ZoneOffset.UTC);
    }
}
