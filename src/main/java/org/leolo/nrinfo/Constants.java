package org.leolo.nrinfo;
import java.sql.Types;
import java.time.ZoneId;

public class Constants {

    public static final String DEFAULT_TIMEZONE_NAME = "Europe/London";
    public static final ZoneId DEFAULT_TIMEZONE = ZoneId.of(DEFAULT_TIMEZONE_NAME);

    public static final int INVITE_KEY_LENGTH = 16;
    public static final int MIN_PASSWORD_LENGTH = 8;
    public static final int MAX_PASSWORD_LENGTH = 72;
    public static class EpsgCode {
        public static final int WGS84 = 4326;
        public static final int UKOS = 27700;
    }

    public static class Identifier {
        public static final String AUTH_COOKIE_NAME = "nrinfo2025_auth";
        public static class Session {
            public static final String USER_ID = "auth_user_id";
        }

        public static final String NAPTAN_CODE_PREFIX_FOR_TIPLOC_CODE = "9100";
    }

    public static class HTMLEntity {
        public static final String FRAC_1_2 = "½";
    }

    public static class Model {
        public static final String GENERIC_POPUP_MESSAGE = "generic_popup_message";
        public static final String LOGIN_REDIRECT_DESTINATION = "destination";
    }

    public static class CacheKey {
        public static final String NATIONAL_SUMMARY = "perfsummary.national";
        public static final String OPERATOR_SUMMARY_TEMPLATE = "perfsummary.operator.%s";

        public static final String OPERATOR_NAME_TEMPLATE = "operator.name.%s";
    }

    public static class Permission {
        public static final String GENERATE_INVITE_KEYS = "INVITE_USER";
        public static final String PURGE_CACHE = "PURGE_CONF_CACHE";

        public static final String VIEW_OTHER_USERS = "VIEW_USERS";
        public static final String ADMIN_FUNC_IN_MENU = "ADMIN_IN_MENU";

        public static final String GENERATE_REPORTS = "GEN_REPORT";
        public static final String GENERATE_ANY_REPORTS = "GEN_ANY_REPORT";
    }

    public static class UserPreferences {
        public static final String SHOW_SCHEDULE_PASS = "schedule_show_pass";
        public static final String SHOW_HEADCODE_IN_SEARCH = "schedule_search_show_headcode";
    }

    public static class UserAttributes {
        public static final String MAX_STARRED_SCHEDULE = "max_stared_sch";
    }

    public static class Configuration {
        public static final String ALLOW_REGISTER = "allow_register";

        public static final String REPORT_GENERATION_THREAD_POOL_SIZE = "report.threadpool.size";

        public static final String MAX_REPORT_AGE = "report.max_age";

        public static final String FORCE_REPLACEMENT_BUS_JOB_DOWNLOAD = "job.rrl.force";
    }

    public static class SQLTypes {
        //Extensions on java.sql.Types
        public static final int DATE_ADJUSTED_DURATION_BASE     = 0x60010000;
        public static final int DATE_ADJUSTED_DURATION_PLUS_DAY = 0x60030000;
        public static final int DATE_ADJUSTED_DURATION_MIUS_DAY = 0x60050000;


        public static final int DURATION_AS_TIME           = DATE_ADJUSTED_DURATION_BASE | Types.TIME;
        public static final int DURATION_AS_TIME_PLUS_DAY  = DATE_ADJUSTED_DURATION_PLUS_DAY | Types.TIME;
        public static final int DURATION_AS_TIME_MINUS_DAY = DATE_ADJUSTED_DURATION_MIUS_DAY | Types.TIME;
        public static final int ADJUSTED_DATE              = DATE_ADJUSTED_DURATION_BASE | Types.DATE;
        public static final int ADJUSTED_DATE_PLUS_DAY     = DATE_ADJUSTED_DURATION_PLUS_DAY | Types.DATE;
        public static final int ADJUSTED_DATE_MINUS_DAY    = DATE_ADJUSTED_DURATION_MIUS_DAY | Types.DATE;
    }

    public static class KeyValueStorageKeys {
        public static final String RPL_LAST_UPDATE = "rpl_last_update";
    }

    public static class AIPrompt {
        public static final String SYSTEM_PERFORMANCE_SUMMARY = """
                Generate a brief summary of the performance of the following train operators
                
                ## Rules
                * DO NOT mention background info nor quote the rules
                * Do not quote exact numbers, you may quite percentage but not required
                * Do not ask further questions
                * Your main task is to give short comment of each sector and an overall comment
                * Give overall comment first, then comment per sectors afterwards if there are more than 1 sector
                * Return the data in Markdown format
                * List sector from worst to best
                
                ## Background info
                * Data are based on the arrival time at final destination
                * Threshold expressed in minutes
                * Threshold is 0 means missing data
                * Delay in exceed of 2 hours are considered as cancelled
                * Data only includes trains departs after 02:00 today
                * 90% on time is bad
                """;
    }
}
