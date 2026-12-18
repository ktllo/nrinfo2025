package org.leolo.nrinfo.controller.web;

import org.leolo.nrinfo.Constants;
import org.leolo.nrinfo.dto.response.schedule.ScheduleDiff;
import org.leolo.nrinfo.enums.OperatingCharacteristic;
import org.leolo.nrinfo.enums.TrainCategory;
import org.leolo.nrinfo.model.*;
import org.leolo.nrinfo.service.*;
import org.leolo.nrinfo.util.DateUtil;
import org.leolo.nrinfo.util.ScheduleUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.sql.SQLException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Controller
public class WebScheduleSearchController {

    private Logger log = LoggerFactory.getLogger(WebScheduleSearchController.class);
    @Autowired
    private ScheduleService scheduleService;
    @Autowired
    private TiplocService tiplocService;
    @Autowired
    private ConfigurationService configurationService;
    @Autowired
    private UserPreferenceService userPreferenceService;
    @Autowired
    private UserScheduleService userScheduleService;
    @Autowired
    private CurrentUserService currentUserService;
    @Autowired
    private UserAttributeService userAttributeService;

    @GetMapping("/schedule_search")
    public String scheduleSearch(Model model) {
        //This is an almost static page
        log.debug("schedule_search requested");
        model.addAttribute("show_headcode", userPreferenceService.getBoolean(Constants.UserPreferences.SHOW_HEADCODE_IN_SEARCH));
        return "schedule_search";
    }

    @GetMapping("/schedule/{uid}/{date}")
    public String viewSchedule(@PathVariable("uid") String uid, @PathVariable("date") String date, Model model) {
        log.info("Full schedule for {} on {} is requested", uid, date);
        //Sanitize the input
        if (uid == null || uid.isEmpty() || date == null || date.isEmpty()) {
            model.addAttribute("error", "Please enter a valid schedule UID and a date for the schedule");
            return "error_";
        }
        Date parsedDate = null;
        try {
            parsedDate = new SimpleDateFormat("yyyy-MM-dd").parse(date);
        } catch (ParseException e) {
            //Bad input
            model.addAttribute("message", "Invalid date format");
            return "error_";
        }
        Duration pastSearchLimit = Duration.ofDays(configurationService.getInt("schedule.retain_period", 0));
        Duration pastSearchDuration = Duration.between(parsedDate.toInstant(), Instant.now());
        if (pastSearchLimit.compareTo(pastSearchDuration) < 0) {
            log.debug("pastSearchLimit is greater than pastSearchDuration");
            model.addAttribute("non_tech_message","Requested schedule is outside retaining period");
            return "error_";
        }

        UUID scheduleUUID = null;
        try {
            scheduleUUID = scheduleService.getScheduleUUID(uid, parsedDate);
        } catch (SQLException e) {
            log.error("Error while getting schedule UUID - {}", e.getMessage(), e);
            model.addAttribute("non_tech_message","Error when getting the train schedule");
            return "error_";
        }
        if (scheduleUUID == null) {
            //Schedule not found
            model.addAttribute("non_tech_message", "Schedule not found");
            return "error_";
        }
        Schedule searchedSchedule = null;
        Schedule displaySchedule = null;
        SimpleDateFormat dfDateOnly = new SimpleDateFormat("yyyy-MM-dd");
        try {
            searchedSchedule = scheduleService.getScheduleByUUID(scheduleUUID);
        } catch (SQLException e) {
            log.error("Error while getting schedule UUID - {}", e.getMessage(), e);
            model.addAttribute("non_tech_message","Error when getting the train schedule");
            return "error_";
        }
        if ("C".equals(searchedSchedule.getStpIndicator())) {
            //Cancelled
            try {
                displaySchedule = scheduleService.getScheduleByUUID(scheduleService.getBaseScheduleUUID(uid, parsedDate));
                model.addAttribute("cancelled", true);
            } catch (SQLException e) {
                log.error("Error while getting schedule UUID - {}", e.getMessage(), e);
                model.addAttribute("non_tech_message","Error when getting the train schedule");
                return "error_";
            }
        } else {
            displaySchedule = searchedSchedule;
            model.addAttribute("cancelled", false);
        }
        try {
            model.addAttribute("cancelled", "C".equals(searchedSchedule.getStpIndicator()));
            model.addAttribute("headcode", displaySchedule.getSignalHeadcode());
            Duration originDepartTime = displaySchedule.getDetailList().getFirst().getDepartureTime();
            if (originDepartTime != null) {
                model.addAttribute("originDepartTime", formatTime(originDepartTime));
            } else {
                log.warn("OriginDepartTime is null");
            }
            model.addAttribute("origin", tiplocService.getDisplayNameByTiplocCode(displaySchedule.getDetailList().getFirst().getLocation()));
            model.addAttribute("destination", tiplocService.getDisplayNameByTiplocCode(displaySchedule.getDetailList().getLast().getLocation()));
            String operatorCode = displaySchedule.getOperator();
            if (!"ZZ".equals(operatorCode)) {
                model.addAttribute("operator", scheduleService.getTrainOperatorName(operatorCode));
            } else {
                model.addAttribute("operator", "unknown operator");
            }
            model.addAttribute("train_category", TrainCategory.getTrainCategory(displaySchedule.getTrainCategory()).getDisplayName());
            model.addAttribute("one_day_schedule", displaySchedule.getStartDate().equals(displaySchedule.getEndDate()));
            SimpleDateFormat sdfDateOnly = new SimpleDateFormat("yyyy-MM-dd");
            model.addAttribute("schedule_start_date", sdfDateOnly.format(displaySchedule.getStartDate()));
            model.addAttribute("schedule_end_date", sdfDateOnly.format(displaySchedule.getEndDate()));
            model.addAttribute("schedule_runs_day", ScheduleUtil.pettyFormatDaysRunsMasks(displaySchedule.getDaysRun()));
            //Operational Characteristics
            ArrayList<String> opChars = new ArrayList<>();
            boolean isQTrain = false;
            if (displaySchedule.getOperatingCharacteristics()!=null) {
                for (char ch : displaySchedule.getOperatingCharacteristics().toCharArray()) {
                    OperatingCharacteristic oc = OperatingCharacteristic.getByCode(ch);
                    if (oc != null) {
                        opChars.add(oc.getDescription());
                    }
                    if (ch == 'Q') {
                        isQTrain = true;
                    }
                }
            }
            model.addAttribute("opChar", opChars);
            model.addAttribute("qTrain", isQTrain);
            model.addAttribute("firstClass", "B".equalsIgnoreCase(displaySchedule.getFirstClass()));
            model.addAttribute("reservations",
                    displaySchedule.getReservations() == null
                    ? "" : displaySchedule.getReservations().toUpperCase()
            );
            log.debug("Retail headcode: {}{}", displaySchedule.getOperator(), displaySchedule.getRetailHeadcode());
            if (displaySchedule.getRetailHeadcode() != null && displaySchedule.getOperator() != null) {
                model.addAttribute("retailHeadcode", String.format("%s%s", displaySchedule.getOperator(), displaySchedule.getRetailHeadcode()));
            } else {
                model.addAttribute("retailHeadcode", null);
            }
            ArrayList<org.leolo.nrinfo.dto.web.ScheduleEntry> scheduleEntries = new ArrayList<>();
            boolean hasPass = false;
            for (ScheduleDetail scheduleEntry : displaySchedule.getDetailList()) {
                org.leolo.nrinfo.dto.web.ScheduleEntry se = new org.leolo.nrinfo.dto.web.ScheduleEntry();
                Tiploc tiploc = tiplocService.getTiplocByTiplocCode(scheduleEntry.getLocation());
                se.setStationName(tiplocService.getDisplayNameByTiplocCode(scheduleEntry.getLocation()));
                se.setPlatform(scheduleEntry.getPlatform());
                se.setCrsCode(tiplocService.getActualCrsCode(scheduleEntry.getLocation()));
                se.setGbttArrivalTime(formatTime(scheduleEntry.getPublicArrivalTime()));
                se.setGbttDepartureTime(formatTime(scheduleEntry.getPublicDepartureTime()));
                if (scheduleEntry.getPassTime() != null) {
                    se.setPassOnly(true);
                    se.setWttArrivalTime("pass");
                    se.setWttDepartureTime(formatTime(scheduleEntry.getPassTime()));
                    hasPass = true;
                } else {
                    se.setPassOnly(false);
                    se.setWttArrivalTime(formatTime(scheduleEntry.getArrivalTime()));
                    se.setWttDepartureTime(formatTime(scheduleEntry.getDepartureTime()));
                }
                se.setEngineeringAllowance(formatAllowance(scheduleEntry.getEngineeringAllowance()));
                se.setPathingAllowance(formatAllowance(scheduleEntry.getPathingAllowance()));
                se.setPerformanceAllowance(formatAllowance(scheduleEntry.getPerformanceAllowance()));
                se.setLineOut(scheduleEntry.getLine());
                se.setPathIn(scheduleEntry.getPath());
                scheduleEntries.add(se);
            }
            model.addAttribute("schedules", scheduleEntries);
            model.addAttribute("hasPass", hasPass);
            model.addAttribute("showPass", userPreferenceService.getBoolean(Constants.UserPreferences.SHOW_SCHEDULE_PASS));
            model.addAttribute("starred", userScheduleService.isScheduleStarred(searchedSchedule, parsedDate));
            model.addAttribute("uid", uid);
            model.addAttribute("date", date);
            model.addAttribute("overlay", ScheduleUtil.isOverlay(displaySchedule));
            return "schedule/display";
        } catch (SQLException e) {
            log.error("Error while getting schedule - {}", e.getMessage(), e);
            model.addAttribute("non_tech_message","Error when getting the train schedule");
            return "error_";
        }
    }

    @GetMapping("/schedule/{uid}/{date}/diff")
    public String viewScheduleDiff(@PathVariable("uid") String uid, @PathVariable("date") String date, Model model) {
        if (uid == null || uid.isEmpty() || date == null || date.isEmpty()) {
            model.addAttribute("error", "Please enter a valid schedule UID and a date for the schedule");
            return "error_";
        }
        Date parsedDate = null;
        try {
            parsedDate = new SimpleDateFormat("yyyy-MM-dd").parse(date);
        } catch (ParseException e) {
            //Bad input
            model.addAttribute("message", "Invalid date format");
            return "error_";
        }
        Duration pastSearchLimit = Duration.ofDays(configurationService.getInt("schedule.retain_period", 0));
        Duration pastSearchDuration = Duration.between(parsedDate.toInstant(), Instant.now());
        if (pastSearchLimit.compareTo(pastSearchDuration) < 0) {
            log.debug("pastSearchLimit is greater than pastSearchDuration");
            model.addAttribute("non_tech_message","Requested schedule is outside retaining period");
            return "error_";
        }
        UUID otherScheduleUUID = null;
        UUID baseScheduleUUID = null;
        try {
            otherScheduleUUID = scheduleService.getScheduleUUID(uid, parsedDate);
            baseScheduleUUID = scheduleService.getBaseScheduleUUID(uid, parsedDate);
        } catch (SQLException e) {
            log.error("Error while getting schedule UUID - {}", e.getMessage(), e);
            model.addAttribute("non_tech_message","Error when getting the train schedule");
            return "error_";
        }
        if (otherScheduleUUID == null) {
            //Schedule not found
            model.addAttribute("non_tech_message", "Schedule not found");
            return "error_";
        }
        if (otherScheduleUUID.equals(baseScheduleUUID)) {
            //Two schedule is identical
            model.addAttribute("non_tech_message", "There are no overlay schedule for the selected date.");
            return viewSchedule(uid, date, model);
        }
        try {
            ScheduleDiff scheduleDiff = null;
            scheduleDiff = scheduleService.getScheduleDifference(baseScheduleUUID, otherScheduleUUID, ScheduleService.WEB_DIFF_TIME_FORMATTER);
            model.addAttribute("scheduleDiff", scheduleDiff);
            Schedule baseSchedule = scheduleService.getScheduleByUUID(baseScheduleUUID);
            Schedule otherSchedule = scheduleService.getScheduleByUUID(otherScheduleUUID);
            if ("C".equals(otherSchedule.getStpIndicator())) {
//                model.addAttribute("non_tech_message", "There are no overlay schedule for the selected date.");
                return viewSchedule(uid, date, model);
            }
            //Shared data
            model.addAttribute("headcode", scheduleDiff.getOtherSummary().getSignalHeadcode());
            model.addAttribute("originDepartTime", scheduleDiff.getOtherSummary().getDepartureTime());
            model.addAttribute("origin", scheduleDiff.getOtherSummary().getOriginDisplayName());
            model.addAttribute("destination", scheduleDiff.getOtherSummary().getDestinationDisplayName());
            model.addAttribute("showPass", userPreferenceService.getBoolean(Constants.UserPreferences.SHOW_SCHEDULE_PASS));
            model.addAttribute("uid", uid);
            model.addAttribute("date", date);
            fillDiffSummary(baseSchedule, model, "base_");
            fillDiffSummary(otherSchedule, model, "other_");
        } catch (SQLException e) {
            log.error("Error while getting schedule - {}", e.getMessage(), e);
            model.addAttribute("non_tech_message","Error when getting the train schedule");
            return "error_";
        }
        return "schedule/show_diff";
    }

    private void fillDiffSummary(Schedule schedule, Model model, String prefix) throws SQLException {
        String baseTocCode = schedule.getOperator();
        if (!"ZZ".equals(baseTocCode)) {
            model.addAttribute(prefix+"operator", scheduleService.getTrainOperatorName(baseTocCode));
        } else {
            model.addAttribute(prefix+"operator", "unknown operator");
        }
        Model trainCategory = model.addAttribute(prefix+"train_category", TrainCategory.getTrainCategory(schedule.getTrainCategory()).getDisplayName());
        model.addAttribute(prefix+"one_day_schedule", schedule.getStartDate().equals(schedule.getEndDate()));
        SimpleDateFormat sdfDateOnly = new SimpleDateFormat("yyyy-MM-dd");
        model.addAttribute(prefix+"schedule_start_date", sdfDateOnly.format(schedule.getStartDate()));
        model.addAttribute(prefix+"schedule_end_date", sdfDateOnly.format(schedule.getEndDate()));
        model.addAttribute(prefix+"schedule_runs_day", ScheduleUtil.pettyFormatDaysRunsMasks(schedule.getDaysRun()));
        //Operational Characteristics
        ArrayList<String> opChars = new ArrayList<>();
        boolean isQTrain = false;
        if (schedule.getOperatingCharacteristics()!=null) {
            for (char ch : schedule.getOperatingCharacteristics().toCharArray()) {
                OperatingCharacteristic oc = OperatingCharacteristic.getByCode(ch);
                if (oc != null) {
                    opChars.add(oc.getDescription());
                }
                if (ch == 'Q') {
                    isQTrain = true;
                }
            }
        }
        model.addAttribute(prefix+"opChar", opChars);
        model.addAttribute(prefix+"qTrain", isQTrain);
        model.addAttribute(prefix+"firstClass", "B".equalsIgnoreCase(schedule.getFirstClass()));
        model.addAttribute(prefix+"reservations",
                schedule.getReservations() == null
                        ? "" : schedule.getReservations().toUpperCase()
        );
        log.debug("Retail headcode: {}{}", schedule.getOperator(), schedule.getRetailHeadcode());
        if (schedule.getRetailHeadcode() != null && schedule.getOperator() != null) {
            model.addAttribute(prefix+"retailHeadcode", String.format("%s%s", schedule.getOperator(), schedule.getRetailHeadcode()));
        } else {
            model.addAttribute(prefix+"retailHeadcode", null);
        }
    }

    private static String formatTime(Duration time) {
        return DateUtil.formatScheduleTime(time);
    }

    private static String formatAllowance(Duration allowance) {
        if (allowance == null) {
            return null;
        }
        if (allowance.toMinutes() == 0) {
            return Constants.HTMLEntity.FRAC_1_2;

        } else {
            return String.format("%2d%s",
                    allowance.toMinutes(),
                    allowance.toSecondsPart() == 0 ? "" : Constants.HTMLEntity.FRAC_1_2);
        }

    }

    @GetMapping("/schedule/starred")
    public String getStarredSchedule(Model model, RedirectAttributes redirectAttributes) {
        //Check login
        if (!currentUserService.isAuthenticated()) {
            redirectAttributes.addFlashAttribute(Constants.Model.LOGIN_REDIRECT_DESTINATION, "/report");
            return "redirect:/login";
        }
        log.debug("Listing starred schedule for user #{}", currentUserService.getUserId());
        List<StarredSchedule> starredSchedules = userScheduleService.getStarredSchedules();
        int maxStar = userAttributeService.getInt(Constants.UserAttributes.MAX_STARRED_SCHEDULE, 0);
        model.addAttribute("starredSchedules", starredSchedules);
        model.addAttribute("count", starredSchedules.size());
        model.addAttribute("maxCount", maxStar);
        double rate = Math.round((starredSchedules.size()*1000.0d)/maxStar)/10.0d;
        model.addAttribute("rate", rate);
        String displayColor;
        if (rate > 80d) {
            displayColor = "red";
        } else if (rate > 60d) {
            displayColor = "yellow";
        } else {
            displayColor = "green";
        }
        model.addAttribute("displayColor", displayColor);
        return "schedule/starred_list";
    }
}
