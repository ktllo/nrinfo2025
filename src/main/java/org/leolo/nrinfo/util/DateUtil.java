package org.leolo.nrinfo.util;

import org.leolo.nrinfo.Constants;

import java.time.Duration;
import java.time.temporal.ChronoUnit;

public class DateUtil {

    public static String formatDuration(Duration duration) {
        return formatDuration(duration, ChronoUnit.SECONDS);
    }

    public static String formatDuration(Duration duration, ChronoUnit truncateTo) {
        if (duration == null) {
            throw new NullPointerException("duration is null");
        }
        if (truncateTo == null) {
            truncateTo = ChronoUnit.SECONDS;
        }
        StringBuilder sb = new StringBuilder();
        long seconds = Math.abs(duration.getSeconds());

        ChronoUnit[] units = {
                ChronoUnit.WEEKS,
                ChronoUnit.DAYS,
                ChronoUnit.HOURS,
                ChronoUnit.MINUTES,
                ChronoUnit.SECONDS
        };
        String[] unitNames = {
                "week",
                "day",
                "hour",
                "minute",
                "second"
        };
        long[] unitSeconds = {
                604800,
                86400,
                3600,
                60,
                1
        };

        boolean started = false;

        for (int i = 0; i < units.length; i++) {
            long value = seconds / unitSeconds[i];
            seconds %= unitSeconds[i];

            if (value > 0) {
                sb.append(" ").append(value)
                        .append(" ")
                        .append(unitNames[i]);
                if (value != 1) {
                    sb.append("s");
                }
                started = true;
            }

            if (units[i] == truncateTo) {
                break;
            }
        }
        if (sb.isEmpty()) {
            //Period is 0
            sb.append("0 ");
            for (int i=0;i<units.length;i++) {
                if (units[i] == truncateTo) {
                    sb.append(unitNames[i]).append("s");
                    break;
                }
            }
        }
        return sb.toString().strip();
    }

    public static String formatFullDuration(Duration duration, ChronoUnit truncateTo) {
        if (duration == null) {
            throw new NullPointerException("duration is null");
        }
        String durationStr = formatDuration(duration, truncateTo);
        if (duration.isZero()) {
            return durationStr;
        }
        if (duration.isPositive()) {
            return "In " + durationStr;
        }
        return durationStr + " ago";
    }

    public static String formatScheduleTime(Duration duration) {
        if (duration == null) {
            return null;
        }
        return String.format("%02d%02d%s",
                duration.toHoursPart(),
                duration.toMinutesPart(),
                duration.toSecondsPart() == 0 ? "": Constants.HTMLEntity.FRAC_1_2
        );
    }
}
