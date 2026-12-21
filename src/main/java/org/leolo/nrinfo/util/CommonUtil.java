package org.leolo.nrinfo.util;

import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.BiPredicate;

public class CommonUtil {

    private static final String [] ALWAYS_LOWER_CASE_NAME = {
            "in",
            "under",
            "by",
            "on",
            "les",
            "en",
            "le"
    };

    private static com.fasterxml.uuid.NoArgGenerator UUIDGenerators = null;
    public static byte[] uuidToBytes(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        byte[] bytes = new byte[16];
        long msb = uuid.getMostSignificantBits();
        long lsb = uuid.getLeastSignificantBits();
        for (int i = 0; i < 8; i++) {
            bytes[i] = (byte) (msb >>> (8 * (7 - i)));
            bytes[8 + i] = (byte) (lsb >>> (8 * (7 - i)));
        }
        return bytes;
    }

    public static UUID bytesToUUID(byte[] bytes) {
        if (bytes == null) {
            return null;
        }
        long msb = 0, lsb = 0;
        for (int i = 0; i < 8; i++) {
            msb = (msb << 8) | (bytes[i] & 0xff);
        }
        for (int i = 8; i < 16; i++) {
            lsb = (lsb << 8) | (bytes[i] & 0xff);
        }
        return new UUID(msb, lsb);
    }

    public static UUID generateUUID() {
        if (UUIDGenerators == null) {
            UUIDGenerators = com.fasterxml.uuid.Generators.timeBasedEpochGenerator();
        }
        return UUIDGenerators.generate();
    }

    public static String toCamelCase(String s) {
        if (s == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        boolean capitalize = true;
        boolean hasHyphen = false;
        for (char ch: s.toCharArray()) {
            if (capitalize) {
                sb.append(Character.toUpperCase(ch));
            } else {
                sb.append(Character.toLowerCase(ch));
            }
            capitalize = switch (ch) {
                case '(', ')', '.', '&', '-' -> true;
                default -> Character.isWhitespace(ch);
            };
            if (ch == '-') {
                hasHyphen = true;
            }
        }
        if (hasHyphen) {
            //Split it into tokens, and uncapitalize if it is one of the preposition
            String round1Result = sb.toString();
            String[] tokens = round1Result.split("-");
            sb = new StringBuilder();
tokens:     for (String token: tokens) {
                if (!sb.isEmpty()) {
                    sb.append('-');
                }
                for (String word: ALWAYS_LOWER_CASE_NAME) {
                    if (word.equalsIgnoreCase(token)) {
                        sb.append(word);
                        continue tokens;
                    }
                }
                sb.append(token);
            }
        }
        return sb.toString();
    }

    public static String formatTime(SimpleDateFormat format, Date time) {
        if (format == null || time == null) {
            return null;
        }
        return format.format(time);
    }

    public static String formatTime(Duration duration, boolean hourParts) {
        if (duration == null) {
            return null;
        }
        if (hourParts) {
            return String.format("%02d:%02d:%02d", duration.toHoursPart(), duration.toMinutesPart(), duration.toSecondsPart());
        } else {
            return String.format("%02d:%02d:%02d", duration.toHours(), duration.toMinutesPart(), duration.toSecondsPart());
        }
    }
    public static String formatTime(Date baseDate,Duration duration, boolean hourParts) {
        if (baseDate == null || duration == null) {
            return null;
        }
        if (baseDate instanceof java.sql.Date) {
            baseDate = new Date(baseDate.getTime());
        }
        if (hourParts && duration.compareTo(Duration.ofDays(1)) >= 0) {
            baseDate = Date.from(baseDate.toInstant().plus(1, ChronoUnit.DAYS));
        }
        String formattedDate = new SimpleDateFormat("yyyy-MM-dd").format(baseDate);
        if (hourParts) {
            return formattedDate+String.format(" %02d:%02d:%02d", duration.toHoursPart(), duration.toMinutesPart(), duration.toSecondsPart());
        } else {
            return formattedDate+String.format(" %02d:%02d:%02d", duration.toHours(), duration.toMinutesPart(), duration.toSecondsPart());
        }
    }

    public static boolean parseBoolean(String value, boolean defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (
                value.equalsIgnoreCase("true") ||
                        value.equalsIgnoreCase("yes") ||
                        value.equalsIgnoreCase("y") ||
                        value.equalsIgnoreCase("on") ||
                        value.equals("1")
        ) {
            return true;
        } else if (
                value.equalsIgnoreCase("false") ||
                        value.equalsIgnoreCase("no") ||
                        value.equalsIgnoreCase("n") ||
                        value.equalsIgnoreCase("off") ||
                        value.equals("0")
        ) {
            return false;
        }
        return defaultValue;
    }

    public static <T> T coalesce(T... values) {
        for (T value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }
    public static <T> List<T> longestCommonSubsequence(List<T> listA, List<T> listB) {
        return longestCommonSubsequence(listA, listB, Objects::equals);
    }
    public static <T> List<T> longestCommonSubsequence(List<T> listA, List<T> listB, BiPredicate<T, T> equals) {
        if (listA == null || listB == null) {
            throw new NullPointerException("listA or listB are null");
        }
        //Build DP table
        int dpTable [][] = new int [listA.size()+1][listB.size()+1];
        for (int i = listA.size()-1; i>=0; i--) {
            for (int j = listB.size()-1; j>=0; j--) {
                if (equals.test(listA.get(i), listB.get(j))) {
                    dpTable[i][j] = dpTable[i+1][j+1] + 1;
                } else {
                    dpTable[i][j] = Math.max(dpTable[i+1][j], dpTable[i][j+1]);
                }
            }
        }
        List<T> resultList = new ArrayList<T>(listA.size()+listB.size());
        for (int i=0,j=0; i<listA.size() && j< listB.size();) {
            if (equals.test(listA.get(i), listB.get(j))) {
                resultList.add(listA.get(i));
                i++;
                j++;
            } else if (dpTable[i+1][j] >= dpTable[i][j+1]) {
                i++;
            } else {
                j++;
            }
        }
        List<T> trimmedList = new ArrayList<>(resultList.size());
        trimmedList.addAll(resultList);
        return trimmedList;
    }

    public static <T> List<T> mergeList(List<T> listA, List<T> listB) {
        return mergeList(listA, listB, Objects::equals);
    }

    public static <T> List<T> mergeList(List<T> listA, List<T> listB, BiPredicate<T, T> equals) {
        if (listA == null || listB == null) {
            throw new NullPointerException("listA or listB are null");
        }
        List<T> lcs = longestCommonSubsequence(listA, listB, equals);
        List<T> resultList = new ArrayList<>(listA.size()+listB.size()-lcs.size());

        int i = 0, j = 0;

        for (T t : lcs) {
            while(!equals.test(listB.get(j), t)) {
                resultList.add(listB.get(j++));
            }
            while(!equals.test(listA.get(i), t)) {
                resultList.add(listA.get(i++));
            }
            resultList.add(t);
            i++;
            j++;
        }
        //Append remaining items
        while (i < listA.size()) {
            resultList.add(listA.get(i++));
        }
        while (j < listB.size()) {
            resultList.add(listB.get(j++));
        }
        return resultList;
    }

}
