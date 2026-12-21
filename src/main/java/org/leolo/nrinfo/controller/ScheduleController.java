package org.leolo.nrinfo.controller;

import org.leolo.nrinfo.dto.request.ScheduleSearch;
import org.leolo.nrinfo.dto.response.ScheduleSearchResult;
import org.leolo.nrinfo.dto.response.TrainSchedule;
import org.leolo.nrinfo.dto.response.TrainScheduleEntry;
import org.leolo.nrinfo.dto.response.TrainScheduleSummary;
import org.leolo.nrinfo.dto.response.schedule.ScheduleDiff;
import org.leolo.nrinfo.dto.response.schedule.ScheduleDiffEntry;
import org.leolo.nrinfo.enums.OperatingCharacteristic;
import org.leolo.nrinfo.enums.PowerType;
import org.leolo.nrinfo.exception.OperationNotPermittedException;
import org.leolo.nrinfo.model.Schedule;
import org.leolo.nrinfo.model.ScheduleAssociation;
import org.leolo.nrinfo.model.ScheduleDetail;
import org.leolo.nrinfo.model.Tiploc;
import org.leolo.nrinfo.enums.TrainCategory;
import org.leolo.nrinfo.service.*;
import org.leolo.nrinfo.util.CommonUtil;
import org.leolo.nrinfo.util.DummyDurationFormatter;
import org.leolo.nrinfo.util.ScheduleUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.sql.SQLException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/schedule")
public class ScheduleController {

    private static Logger log = LoggerFactory.getLogger(ScheduleController.class);
    @Autowired private APIAuthenticationService authenticationService;
    @Autowired private UserPermissionService userPermissionService;
    @Autowired private CurrentUserService currentUserService;
    @Autowired private UserScheduleService userScheduleService;

    @Autowired
    private ScheduleService scheduleService;
    @Autowired
    private TiplocService tiplocService;

    @GetMapping("/{uid}/{date}/summary")
    public ResponseEntity<?> getScheduleSummaryByDate(
            @PathVariable("uid") String uid,
            @PathVariable("date") String date
    ) {
        log.info("Schedule for {} on {} is requested", uid, date);
        //Parse the date
        Date parsedDate = null;
        try {
            parsedDate = new SimpleDateFormat("yyyy-MM-dd").parse(date);
        } catch (ParseException e) {
            //Bad input
            return ResponseUtil.buildBadRequestResponse("Invalid date format");
        }
        UUID scheduleUUID = null;
        try {
            scheduleUUID = scheduleService.getScheduleUUID(uid, parsedDate);
        } catch (SQLException e) {
            log.error("Error while getting schedule UUID - {}", e.getMessage(), e);
            return ResponseUtil.buildFullErrorResponse("Database error", "There are issue retriving data. Try again later.");
        }
        if (scheduleUUID == null) {
            //No schedule is available
            return ResponseUtil.buildNotFoundResponse();
        }
        Schedule schedule = null;
        try {
            schedule = scheduleService.getScheduleByUUID(scheduleUUID);
        } catch (SQLException e) {
            log.error("Error while getting schedule UUID - {}", e.getMessage(), e);
            return ResponseUtil.buildFullErrorResponse("Database error", "There are issue retriving data. Try again later.");
        }
        if (Objects.equals(schedule.getStpIndicator(), "C")) {
            //The train has been cancelled
            return ResponseUtil.buildNotFoundResponse("Train cancelled by overlay");
        }
        TrainScheduleSummary trainSchedule = null;
        try {
            trainSchedule = fillSummary(schedule, parsedDate);
        } catch (SQLException e) {
            log.error("Error while getting schedule UUID - {}", e.getMessage(), e);
            return ResponseUtil.buildFullErrorResponse("Database error", "There are issue retriving data. Try again later.");
        }
        return ResponseEntity.ok(Map.of("result","success", "schedule", trainSchedule));
    }

    private TrainScheduleSummary fillSummary(Schedule schedule, Date parsedDate) throws SQLException {
        TrainScheduleSummary trainSchedule = new TrainScheduleSummary();
        TreeSet<String> tiplocs = new TreeSet<>();
        for (ScheduleDetail sd: schedule.getDetailList()) {
            tiplocs.add(sd.getLocation());
        }
        Map<String, Tiploc> locations = tiplocService.getTiplocsByTiplocCodes(tiplocs);
        trainSchedule.setTrainUid(schedule.getTrainUid());


        if (schedule.getOperator()==null) {
            //Try to get it from base schedule
            Schedule baseSchedule = null;
            baseSchedule = scheduleService.getScheduleByUUID(scheduleService.getBaseScheduleUUID(schedule.getTrainUid(), parsedDate));

            if (baseSchedule == null || baseSchedule.getOperator() == null) {
                trainSchedule.setTrainOperator("Unknown");
            } else {
                log.debug("No TOC info for applicable schedule but found operator {} in base schedule", baseSchedule.getOperator());
                trainSchedule.setTrainOperator(scheduleService.getTrainOperatorName(baseSchedule.getOperator()));
            }
        } else {
            trainSchedule.setTrainOperator(scheduleService.getTrainOperatorName(schedule.getOperator()));
        }
        trainSchedule.setTrainType(TrainCategory.getTrainCategory(schedule.getTrainCategory()).getDisplayName());
        DummyDurationFormatter fullTime = new DummyDurationFormatter();
        if (!tiplocs.isEmpty()) {
            ScheduleDetail firstLocation = schedule.getDetailList().getFirst();
            ScheduleDetail lastLocation = schedule.getDetailList().getLast();
            trainSchedule.setOrigin(locations.get(firstLocation.getLocation()).getTiplocCode());
            trainSchedule.setDestination(locations.get(lastLocation.getLocation()).getTiplocCode());
            trainSchedule.setOriginDisplayName(tiplocService.getDisplayNameByTiplocCode(trainSchedule.getOrigin()));
            trainSchedule.setDestinationDisplayName(tiplocService.getDisplayNameByTiplocCode(trainSchedule.getDestination()));
            if (firstLocation.getPublicDepartureTime() == null) {
                trainSchedule.setDepartureTime(fullTime.format(firstLocation.getDepartureTime(), parsedDate));
            } else {
                trainSchedule.setDepartureTime(fullTime.format(firstLocation.getPublicDepartureTime(), parsedDate));
            }
            if (lastLocation.getPublicArrivalTime() == null) {
                trainSchedule.setArrivalTime(fullTime.format(lastLocation.getArrivalTime(), parsedDate));
            } else {
                trainSchedule.setArrivalTime(fullTime.format(lastLocation.getPublicArrivalTime(), parsedDate));
            }
        }
        return trainSchedule;
    }

    @GetMapping("{uid}/{date}")
    public ResponseEntity<?> getScheduleByDate(
            @PathVariable("uid") String uid,
            @PathVariable("date") String date
    )  throws SQLException, ParseException {
        log.info("Full schedule for {} on {} is requested", uid, date);
        //Parse the date
        Date parsedDate = null;
        try {
            parsedDate = new SimpleDateFormat("yyyy-MM-dd").parse(date);
        } catch (ParseException e) {
            //Bad input
            return ResponseUtil.buildBadRequestResponse("Invalid date format");
        }
        //TODO: Limit the past schedule search
        UUID scheduleUUID = null;
        try {
            scheduleUUID = scheduleService.getScheduleUUID(uid, parsedDate);
        } catch (SQLException e) {
            log.error("Error while getting schedule UUID - {}", e.getMessage(), e);
            return ResponseUtil.buildFullErrorResponse("Database error", "There are issue retriving data. Try again later.");
        }
        if (scheduleUUID == null) {
            //No schedule is available
            return ResponseUtil.buildNotFoundResponse();
        }
        Schedule schedule = null;
        SimpleDateFormat dfDateOnly = new SimpleDateFormat("yyyy-MM-dd");
        try {
            schedule = scheduleService.getScheduleByUUID(scheduleUUID);
        } catch (SQLException e) {
            log.error("Error while getting schedule UUID - {}", e.getMessage(), e);
            return ResponseUtil.buildFullErrorResponse("Database error", "There are issue retriving data. Try again later.");
        }
        if (Objects.equals(schedule.getStpIndicator(), "C")) {
            //The train has been cancelled
            return ResponseUtil.buildNotFoundResponse("Train cancelled by overlay");
        }
        log.debug("Displaying schedule {}", scheduleUUID);
        TrainSchedule trainSchedule = new TrainSchedule();
        TreeSet<String> tiplocs = new TreeSet<>();
        for (ScheduleDetail sd: schedule.getDetailList()) {
            tiplocs.add(sd.getLocation());
        }
        Map<String, Tiploc> locations = tiplocService.getTiplocsByTiplocCodes(tiplocs);
        trainSchedule.setTrainUid(schedule.getTrainUid());
        try {
            if (schedule.getOperator()==null) {
                //Try to get it from base schedule
                Schedule baseSchedule = null;
                baseSchedule = scheduleService.getScheduleByUUID(scheduleService.getBaseScheduleUUID(uid, parsedDate));

                if (baseSchedule == null || baseSchedule.getOperator() == null) {
                    trainSchedule.setTrainOperator("Unknown");
                } else {
                    log.debug("No TOC info for applicable schedule but found operator {} in base schedule", baseSchedule.getOperator());
                    trainSchedule.setTrainOperator(scheduleService.getTrainOperatorName(baseSchedule.getOperator()));
                }
            } else {
                trainSchedule.setTrainOperator(scheduleService.getTrainOperatorName(schedule.getOperator()));
            }
        } catch (SQLException e) {
            log.error("Error while getting schedule UUID - {}", e.getMessage(), e);
            return ResponseUtil.buildFullErrorResponse("Database error", "There are issue retriving data. Try again later.");
        }
        trainSchedule.setTrainType(TrainCategory.getTrainCategory(schedule.getTrainCategory()).getDisplayName());
        trainSchedule.setScheduleStartDate(dfDateOnly.format(schedule.getStartDate()));
        trainSchedule.setScheduleEndDate(dfDateOnly.format(schedule.getEndDate()));
        trainSchedule.setScheduleDayRuns(ScheduleUtil.formatDaysRunsMasks(schedule.getDaysRun()));
        trainSchedule.setHeadcode(schedule.getSignalHeadcode());
        if (schedule.getOperator() != null && schedule.getRetailHeadcode() != null) {
            trainSchedule.setRetailCode(schedule.getOperator() + schedule.getRetailHeadcode());
        }
        trainSchedule.setPowerType(PowerType.fromCode(schedule.getPowerType()).getDescription());
        trainSchedule.setPlannedSpeed(schedule.getPlannedSpeed());
        trainSchedule.setTimingLoad(scheduleService.getTimingLoad(schedule));
        if (schedule.getOperatingCharacteristics() != null) {
            for (char ch : schedule.getOperatingCharacteristics().toCharArray()) {
                OperatingCharacteristic oc = OperatingCharacteristic.getByCode(ch);
                if (oc != null) {
                    trainSchedule.getOperatingCharacteristic().add(oc.getDescription());
                }
            }
        }
        List<ScheduleAssociation> associations = scheduleService.getScheduleAssociation(schedule.getTrainUid(), parsedDate);
        SimpleDateFormat fullTime = new SimpleDateFormat("HH:mm:ss");
        if (!tiplocs.isEmpty()) {
            ScheduleDetail firstLocation = schedule.getDetailList().getFirst();
            ScheduleDetail lastLocation = schedule.getDetailList().getLast();
            trainSchedule.setOrigin(locations.get(firstLocation.getLocation()).getDescription());
            trainSchedule.setDestination(locations.get(lastLocation.getLocation()).getDescription());
            if (firstLocation.getPublicDepartureTime() == null) {
                trainSchedule.setDepartureTime(CommonUtil.formatTime(parsedDate, firstLocation.getDepartureTime(), true));
            } else {
                trainSchedule.setDepartureTime(CommonUtil.formatTime(parsedDate, firstLocation.getPublicDepartureTime(), true));
            }
            if (lastLocation.getPublicArrivalTime() == null) {
                trainSchedule.setArrivalTime(CommonUtil.formatTime(parsedDate, lastLocation.getArrivalTime(), true));
            } else {
                trainSchedule.setArrivalTime(CommonUtil.formatTime(parsedDate, lastLocation.getPublicArrivalTime(), true));
            }
        }
        for (ScheduleDetail sd: schedule.getDetailList()) {
            TrainScheduleEntry entry = fillEntryInfo(sd, parsedDate);
            int instance = sd.getLocationInstance();
            ScheduleAssociation sa = scheduleService.getAssociation(associations, schedule.getTrainUid(), sd.getLocation(), instance);
            if (sa != null) {
                log.info("Association found! {}", sa);
                if (!sa.getStpIndicator().equalsIgnoreCase("C") && sa.getAssocCategory() != null) {
                    TrainScheduleEntry.Association association = new TrainScheduleEntry.Association();
                    if (sa.getAssocCategory().equals("N")) {
                        //Further subdivide this into P (Previous) and N (Next)
                        if (schedule.getTrainUid().equalsIgnoreCase(sa.getBaseUid())) {
                            association.setAssociationType("N");
                        } else {
                            association.setAssociationType("P");
                        }
                    } else {
                        association.setAssociationType(sa.getAssocCategory());
                    }
                    //Try to get the summary of the associated train
                    UUID assocUUID = scheduleService.getScheduleUUID(
                            sa.getBaseUid().equalsIgnoreCase(schedule.getTrainUid())
                                    ?sa.getAssocUid()
                                    :sa.getBaseUid(),
                            parsedDate
                    );
                    association.setOtherTrain(fillSummary(scheduleService.getScheduleByUUID(assocUUID), parsedDate));
                    if (entry != null) {
                        entry.setAssociation(association);
                    }
                }
            }
            trainSchedule.getLocations().add(entry);
        }

        if (currentUserService.isAuthenticated()) {
            trainSchedule.setStarred(userScheduleService.isScheduleStarred(schedule, parsedDate));
        }
        return ResponseEntity.ok(Map.of("result","success", "schedule", trainSchedule));
    }

    private TrainScheduleEntry fillEntryInfo(ScheduleDetail detail, Date baseDate) {
        SimpleDateFormat fullTime = new SimpleDateFormat("HH:mm:ss");
        TrainScheduleEntry entry = new TrainScheduleEntry();
        Tiploc tiploc = tiplocService.getTiplocByTiplocCode(detail.getLocation());
        if (tiploc == null) {
            log.warn("No tiploc record found for location {}", detail.getLocation());
            return null;
        }
        entry.setTiplocCode(tiploc.getTiplocCode());
        entry.setLocationName(tiploc.getDescription());
        entry.setDisplayName(tiplocService.getDisplayNameByTiplocCode(tiploc.getTiplocCode()));
        entry.setCrsCode(tiploc.getCrsCode());
        //Fill in the time
        entry.setWttArrivalTime(CommonUtil.formatTime(baseDate, detail.getArrivalTime(), true));
        entry.setWttPassTime(CommonUtil.formatTime(baseDate, detail.getPassTime(), true));
        entry.setWttDepartureTime(CommonUtil.formatTime(baseDate, detail.getDepartureTime(), true));
        entry.setGbttArrivalTime(CommonUtil.formatTime(baseDate, detail.getPublicArrivalTime(), true));
        entry.setGbttDepartureTime(CommonUtil.formatTime(baseDate, detail.getPublicDepartureTime(), true));
        //Pathing
        //Path in, Line out
        entry.setPath(detail.getPath());
        entry.setPlatform(detail.getPlatform());
        entry.setLine(detail.getLine());
        //Allowance
        entry.setPathingAllowance(CommonUtil.formatTime(detail.getPathingAllowance(), false));
        entry.setPerformanceAllowance(CommonUtil.formatTime(detail.getPerformanceAllowance(), false));
        entry.setEngineeringAllowance(CommonUtil.formatTime(detail.getEngineeringAllowance(), false));
        return entry;
    }

    @RequestMapping(
            path = "/old_search",
            method = RequestMethod.POST
    ) public ResponseEntity<?> oldSearch(
            @RequestBody ScheduleSearch searchParameter
    ) {
        boolean isAuthenticated = authenticationService.isAuthenticated();
        ScheduleSearch.ValidateMode validateMode = null;
        int userId = -1;
        TreeMap<String, Object> result = new TreeMap<>();
        result.put("result", "success");
        if (!isAuthenticated) {
            log.debug("User is not authenticated, will restrict the search");
            validateMode = ScheduleSearch.ValidateMode.PUBLIC;
        } else {
            userId = authenticationService.getUserId();
            log.debug("User is authenticated with UID {}", userId);
            if (userPermissionService.hasPermission("SUPER_SCH_SEARCH")) {
                validateMode = ScheduleSearch.ValidateMode.SUPER;
            } else {
                validateMode = ScheduleSearch.ValidateMode.REGULAR;
            }
        }
        log.debug("Validate mode: {}", validateMode);
        searchParameter.normalize();
        searchParameter.validate(validateMode);
        List<ScheduleSearchResult> searchResult = new ArrayList<>();
        HashSet<String> locationGroupMember = new HashSet<>();
        HashSet<String> searchedLocations = new HashSet<>();
        searchedLocations.add(searchParameter.getLocation());
        if (searchParameter.getPreviousVia() != null) {
            locationGroupMember.add(searchParameter.getPreviousVia());
        }
        if (searchParameter.getWillGoVia() != null) {
            locationGroupMember.add(searchParameter.getWillGoVia());
        }
        log.debug("Search parameter: {}", searchParameter);
        try {
            searchedLocations.addAll(tiplocService.getGroupMembers(searchParameter.getLocation()));
            locationGroupMember.addAll(searchedLocations);
            if (searchParameter.getPreviousVia() != null) {
                locationGroupMember.addAll(tiplocService.getGroupMembers(searchParameter.getPreviousVia()));
            }
            if (searchParameter.getWillGoVia() != null) {
                locationGroupMember.addAll(tiplocService.getGroupMembers(searchParameter.getWillGoVia()));
            }
            List<UUID> trainUuids = scheduleService.searchTrainSchedule(searchParameter);
            for (UUID uuid: trainUuids) {
                ScheduleSearchResult scheduleSearchResult = new ScheduleSearchResult();
                Schedule schedule = scheduleService.getScheduleByUUID(uuid);
                Schedule baseSchedule = null;
                scheduleSearchResult.setSummary(fillSummary(schedule, searchParameter.getFromTime()));
                scheduleSearchResult.getSummary().setStpIndicator(schedule.getStpIndicator());
                if ("C".equalsIgnoreCase(schedule.getStpIndicator())) {
                    //This is a cancellation, we want to include the base schedule
                    baseSchedule = scheduleService.getScheduleByUUID(scheduleService.getBaseScheduleUUID(schedule.getTrainUid(),searchParameter.getFromTime()));
                    scheduleSearchResult.setBaseSchedule(fillSummary(baseSchedule, searchParameter.getFromTime()));
                }
                if (searchParameter.getLocation() != null) {
                    for (ScheduleDetail scheduleDetail : schedule.getDetailList()) {
                        if (locationGroupMember.contains(scheduleDetail.getLocation())) {
                            scheduleSearchResult.getOtherDetails().add(fillEntryInfo(scheduleDetail, null));
                        }
                    }
                    if (baseSchedule != null) {
                        for (ScheduleDetail scheduleDetail : baseSchedule.getDetailList()) {
                            if (locationGroupMember.contains(scheduleDetail.getLocation())) {
                                scheduleSearchResult.getOtherDetails().add(fillEntryInfo(scheduleDetail, null));
                            }
                        }
                    }
                }
                searchResult.add(scheduleSearchResult);
            }
            if (searchParameter.getLocation() != null) {
                result.put("searched_locations", searchedLocations);
            }
            result.put("schedules", searchResult);
        } catch (SQLException e) {
            log.error("There are error when searching for schedule - {}", e.getMessage(), e);
            return ResponseUtil.buildFullErrorResponse("Unable to search train schedule","There are error when searching train schedule. Please try again later.");
        }
        return ResponseEntity.ok(result);
    }
    @RequestMapping(
            path = "/search",
            method = RequestMethod.POST
    ) public ResponseEntity<?> search(
            @RequestBody ScheduleSearch searchParameter
    ) {
        boolean isAuthenticated = authenticationService.isAuthenticated();
        ScheduleSearch.ValidateMode validateMode = null;
        int userId = -1;
        TreeMap<String, Object> result = new TreeMap<>();
        result.put("result", "success");
        if (!isAuthenticated) {
            log.debug("User is not authenticated, will restrict the search");
            validateMode = ScheduleSearch.ValidateMode.PUBLIC;
        } else {
            userId = authenticationService.getUserId();
            log.debug("User is authenticated with UID {}", userId);
            if (userPermissionService.hasPermission("SUPER_SCH_SEARCH")) {
                validateMode = ScheduleSearch.ValidateMode.SUPER;
            } else {
                validateMode = ScheduleSearch.ValidateMode.REGULAR;
            }
        }
        log.debug("Validate mode: {}", validateMode);
        searchParameter.normalize();
        searchParameter.validate(validateMode);
        List<ScheduleSearchResult> searchResult = new ArrayList<>();
        HashSet<String> locationGroupMember = new HashSet<>();
        HashSet<String> searchedLocations = new HashSet<>();
        searchedLocations.add(searchParameter.getLocation());
        if (searchParameter.getPreviousVia() != null) {
            locationGroupMember.add(searchParameter.getPreviousVia());
        }
        if (searchParameter.getWillGoVia() != null) {
            locationGroupMember.add(searchParameter.getWillGoVia());
        }
        log.debug("Search parameter: {}", searchParameter);
        try {
            result.put("schedules", scheduleService.searchTrainScheduleForScheduleSearchResult(searchParameter));
            result.put("searched_locations", searchedLocations);
            result.put("search_parameter", searchParameter);
        } catch (SQLException e) {
            log.error("There are error when searching for schedule - {}", e.getMessage(), e);
            return ResponseUtil.buildFullErrorResponse("Unable to search train schedule","There are error when searching train schedule. Please try again later.");
        }
        return ResponseEntity.ok(result);
    }

    @PutMapping("{uid}/{date}/star")
    public ResponseEntity<?> setStar(
            @PathVariable("uid") String uid,
            @PathVariable("date") String date
    ) {
        if (!currentUserService.isAuthenticated()) {
            return ResponseUtil.buildUnauthorizedResponse();
        }
        Date parsedDate = null;
        try {
            parsedDate = new SimpleDateFormat("yyyy-MM-dd").parse(date);
        } catch (ParseException e) {
            //Bad input
            return ResponseUtil.buildBadRequestResponse("Invalid date format");
        }
        UUID scheduleUUID = null;
        try {
            scheduleUUID = scheduleService.getScheduleUUID(uid, parsedDate);
        } catch (SQLException e) {
            log.error("Error while getting schedule UUID - {}", e.getMessage(), e);
            return ResponseUtil.buildFullErrorResponse("Database error", "There are issue retriving data. Try again later.");
        }
        if (scheduleUUID == null) {
            //No schedule is available
            return ResponseUtil.buildNotFoundResponse();
        }
        try {
            userScheduleService.starSchedule(scheduleUUID, parsedDate);
        } catch (OperationNotPermittedException onpe) {
            return ResponseEntity.status(onpe.getStatus()).body(Map.of("result", "failed", "message", onpe.getMessage()));
        }
        return ResponseEntity.ok(Map.of("result","success"));
    }

    @DeleteMapping("{uid}/{date}/star")
    public ResponseEntity<?> unsetStar(
            @PathVariable("uid") String uid,
            @PathVariable("date") String date
    ) {
        if (!currentUserService.isAuthenticated()) {
            return ResponseUtil.buildUnauthorizedResponse();
        }
        Date parsedDate = null;
        try {
            parsedDate = new SimpleDateFormat("yyyy-MM-dd").parse(date);
        } catch (ParseException e) {
            //Bad input
            return ResponseUtil.buildBadRequestResponse("Invalid date format");
        }
        UUID scheduleUUID = null;
        try {
            scheduleUUID = scheduleService.getScheduleUUID(uid, parsedDate);
        } catch (SQLException e) {
            log.error("Error while getting schedule UUID - {}", e.getMessage(), e);
            return ResponseUtil.buildFullErrorResponse("Database error", "There are issue retriving data. Try again later.");
        }
        if (scheduleUUID == null) {
            //No schedule is available
            return ResponseUtil.buildNotFoundResponse();
        }
        userScheduleService.unstarSchedule(scheduleUUID, parsedDate);
        return ResponseEntity.ok(Map.of("result","success"));
    }

    @RequestMapping(
            value = "{uid}/{date}/diff",
            method = RequestMethod.GET
    )
    public ResponseEntity<?> getSchedules(
            @PathVariable("uid") String uid,
            @PathVariable("date") String date,
            @RequestParam(value = "mode", required = false, defaultValue = "") String mode
    ) {
        Date parsedDate = null;
        try {
            parsedDate = new SimpleDateFormat("yyyy-MM-dd").parse(date);
        } catch (ParseException e) {
            //Bad input
            return ResponseUtil.buildBadRequestResponse("Invalid date format");
        }
        UUID overlayUUID = null;
        UUID baseUUID = null;
        try {
            overlayUUID = scheduleService.getScheduleUUID(uid, parsedDate);
            baseUUID = scheduleService.getBaseScheduleUUID(uid, parsedDate);
        } catch (SQLException e) {
            log.error("Error while getting schedule UUID - {}", e.getMessage(), e);
            return ResponseUtil.buildFullErrorResponse("Database error", "There are issue retrieving data. Try again later.");
        }
        log.debug("Base: {}, overlay: {}", baseUUID, overlayUUID);
        if (baseUUID == null || overlayUUID == null) {
            log.error("One of the UUID is null!");
            return ResponseUtil.buildFullErrorResponse("Unknown error", "An unknown error occurred.");
        }
        ScheduleDiff scheduleDiff = null;
        try {
            scheduleDiff = scheduleService.getScheduleDifference(baseUUID, overlayUUID, ScheduleService.JSON_DIFF_TIME_FORMATTER);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        } catch (NullPointerException e) {
            log.warn("Seems that the schedule does not exist");
            return ResponseUtil.buildNotFoundResponse();
        }
        if ("simple".equalsIgnoreCase(mode)) {
            scheduleDiff.setLocations(scheduleDiff.getLocations().stream().filter(
                    ScheduleDiffEntry::isDifferent
            ).collect(Collectors.toList()));
        }
        return ResponseEntity.ok(scheduleDiff);
    }

    @RequestMapping(
            value = "diff",
            method = RequestMethod.POST
    )
    public ResponseEntity<?> diff(
            @RequestBody org.leolo.nrinfo.dto.request.ScheduleDiff diff,
            @RequestParam(value = "mode", required = false, defaultValue = "") String mode
    ) {
        if (!diff.validate()) {
            return ResponseUtil.buildBadRequestResponse("Invalid format");
        }
        Date baseDate = null;
        Date otherDate = null;
        try {
            baseDate = new SimpleDateFormat("yyyy-MM-dd").parse(diff.getBaseDate());
            otherDate = new SimpleDateFormat("yyyy-MM-dd").parse(diff.getOtherDate());
        } catch (ParseException e) {
            //Bad input
            return ResponseUtil.buildBadRequestResponse("Invalid date format");
        }
        UUID baseUUID = null;
        UUID otherUUID = null;
        try {
            baseUUID = scheduleService.getScheduleUUID(diff.getBaseUid(), baseDate);
            otherUUID = scheduleService.getScheduleUUID(diff.getOtherUid(), otherDate);
        } catch (SQLException e) {
            log.error("Error while getting schedule UUID - {}", e.getMessage(), e);
            return ResponseUtil.buildFullErrorResponse("Database error", "There are issue retrieving data. Try again later.");
        }
        if (baseUUID == null) {
            return ResponseUtil.buildBadRequestResponse("Cannot find base schedule");
        }
        if (otherUUID == null) {
            return ResponseUtil.buildBadRequestResponse("Cannot find other schedule");
        }

        ScheduleDiff scheduleDiff = null;
        try {
            scheduleDiff = scheduleService.getScheduleDifference(baseUUID, otherUUID, ScheduleService.JSON_DIFF_TIME_FORMATTER);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        } catch (NullPointerException e) {
            log.warn("Seems that the schedule does not exist");
            return ResponseUtil.buildNotFoundResponse();
        }
        if ("simple".equalsIgnoreCase(mode)) {
            scheduleDiff.setLocations(scheduleDiff.getLocations().stream().filter(
                    ScheduleDiffEntry::isDifferent
            ).collect(Collectors.toList()));
        }
        return ResponseEntity.ok(scheduleDiff);
    }

}
