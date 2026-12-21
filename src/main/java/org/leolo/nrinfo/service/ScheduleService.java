package org.leolo.nrinfo.service;

import org.jetbrains.annotations.NotNull;
import org.leolo.nrinfo.Constants;
import org.leolo.nrinfo.dao.DatabaseOperationResult;
import org.leolo.nrinfo.dao.ScheduleDao;
import org.leolo.nrinfo.dao.TrainOperatorDao;
import org.leolo.nrinfo.dto.external.networkrail.Schedule;
import org.leolo.nrinfo.dto.request.ScheduleSearch;
import org.leolo.nrinfo.dto.response.ScheduleSearchResult;
import org.leolo.nrinfo.dto.response.TrainScheduleEntry;
import org.leolo.nrinfo.dto.response.TrainScheduleSummary;
import org.leolo.nrinfo.dto.response.schedule.ScheduleDiff;
import org.leolo.nrinfo.dto.response.schedule.ScheduleDiffEntry;
import org.leolo.nrinfo.enums.PowerType;
import org.leolo.nrinfo.enums.TrainCategory;
import org.leolo.nrinfo.model.ScheduleAssociation;
import org.leolo.nrinfo.model.ScheduleDetail;
import org.leolo.nrinfo.model.Tiploc;
import org.leolo.nrinfo.util.CommonUtil;
import org.leolo.nrinfo.util.DateUtil;
import org.leolo.nrinfo.util.DummyDurationFormatter;
import org.leolo.nrinfo.util.MiscUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import scala.Tuple2;

import java.sql.SQLException;
import java.sql.Time;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class ScheduleService {

    private Logger log = LoggerFactory.getLogger(ScheduleService.class);

    @Autowired private ScheduleDao scheduleDao;
    @Autowired
    private TrainOperatorDao trainOperatorDao;
    @Autowired private GenericCacheService genericCacheService;
    @Autowired
    private TiplocService tiplocService;

    public DatabaseOperationResult processAssociationBatch(Collection<org.leolo.nrinfo.dto.external.networkrail.Association> associations) {
        DatabaseOperationResult result = new DatabaseOperationResult();
        // We only have insert and delete
        ArrayList<ScheduleAssociation> toInsert = new ArrayList<>(associations.size());
        ArrayList<ScheduleAssociation> toDelete = new ArrayList<>(associations.size());
        for (org.leolo.nrinfo.dto.external.networkrail.Association association : associations) {
            if ("create".equalsIgnoreCase(association.getTransactionType())) {
                toInsert.add(association.toModel());
            } else if ("delete".equalsIgnoreCase(association.getTransactionType())) {
                toDelete.add(association.toModel());
            } else {
                log.warn("Unknown transaction type {} for association record", association.getTransactionType());
            }
        }
        try {
            result = result.add(scheduleDao.insertAssociation(toInsert));
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        log.info("Association Batch : Batch Size {}, Inserted {}, Updated {}, Deleted {}",
                associations.size(), result.getInserted(), result.getUpdated(), result.getDeleted());
        return result;
    }

    public DatabaseOperationResult processScheduleBatch(Collection<Schedule> schedules) {
        DatabaseOperationResult result = new DatabaseOperationResult();
        try {
            for (Schedule schedule : schedules) {
                org.leolo.nrinfo.model.Schedule scheduleModel = schedule.toModel();
                processCrossDaySchedule(scheduleModel);
                if (schedule.getTransactionType().equalsIgnoreCase("create")) {
                    result = result.add(scheduleDao.insertSchedule(scheduleModel));
                } else if (schedule.getTransactionType().equalsIgnoreCase("delete")) {
                    result = result.add(scheduleDao.deleteSchedule(scheduleModel));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        log.info("Schedule Batch : Batch Size {}, Inserted {}, Updated {}, Deleted {}",
                schedules.size(), result.getInserted(), result.getUpdated(), result.getDeleted());
        return result;
    }

    public void processCrossDaySchedule(org.leolo.nrinfo.model.Schedule schedule) {
        Duration lastTime = null;
        boolean addDay = false;
        schedule:
        for (ScheduleDetail sd: schedule.getDetailList()) {
            if (addDay) {
                //We need to add a day to the time anyway, we don't have to check anything
                sd.setPublicArrivalTime(addDay(sd.getPublicArrivalTime()));
                sd.setArrivalTime(addDay(sd.getArrivalTime()));
                sd.setPassTime(addDay(sd.getPassTime()));
                sd.setDepartureTime(addDay(sd.getDepartureTime()));
                sd.setPublicDepartureTime(addDay(sd.getPublicDepartureTime()));
                //No need to check
                continue schedule;
            }
            if (lastTime != null) {
                if (sd.getArrivalTime()!=null && sd.getArrivalTime().compareTo(lastTime) < 0) {
                    sd.setArrivalTime(addDay(sd.getArrivalTime()));
                    addDay = true;
                }
                if (sd.getPublicArrivalTime()!=null && sd.getPublicArrivalTime().compareTo(lastTime) < 0) {
                    sd.setPublicArrivalTime(addDay(sd.getPublicArrivalTime()));
                    addDay = true;
                }
                if (sd.getPassTime()!=null && sd.getPassTime().compareTo(lastTime) < 0) {
                    sd.setPassTime(addDay(sd.getPassTime()));
                    addDay = true;
                }
                if (sd.getDepartureTime()!=null && sd.getDepartureTime().compareTo(lastTime) < 0) {
                    sd.setDepartureTime(addDay(sd.getDepartureTime()));
                    addDay = true;
                }
                if (sd.getPublicDepartureTime()!=null && sd.getPublicDepartureTime().compareTo(lastTime) < 0) {
                    sd.setPublicDepartureTime(addDay(sd.getPublicDepartureTime()));
                    addDay = true;
                }
            }
            lastTime = MiscUtil.max(
                    lastTime,
                    sd.getPublicArrivalTime(),
                    sd.getArrivalTime(),
                    sd.getPassTime(),
                    sd.getPublicDepartureTime(),
                    sd.getDepartureTime()
            );
        }
    }

    Time addDay(Time time) {
        if (time == null) {
            return null;
        }
        return new Time(time.getTime() + 86400000);
    }

    Duration addDay(Duration duration) {
        if (duration == null) {
            return null;
        }
        return duration.plus(Duration.ofDays(1));
    }

    @Scheduled(cron = "30 0 22 * * *")
    public void finalizeScheduleCache() {
        Instant date = Instant.now().truncatedTo(ChronoUnit.DAYS).plus(1, ChronoUnit.DAYS);
        log.info("Finalize Schedule Cache for {}", date);
        //Step 1: Rebuild the cache
        buildScheduleCache(date);
        //Step 2: Copy over
        try {
            scheduleDao.finalizeCache(date);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        log.info("Finalized Schedule Cache for {}", date);
    }

    public void buildScheduleCache(Instant date) {
        log.debug("Building schedule cache for {}", date);
        try {
            scheduleDao.cacheSchedule(date);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void pruneSchedule(Instant cutoff) {
        try {
            scheduleDao.pruneSchedule(cutoff);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void insertSchedule(org.leolo.nrinfo.model.Schedule schedule) throws SQLException {
        processCrossDaySchedule(schedule);
        scheduleDao.insertSchedule(schedule);
    }

    public void deleteSchedule(org.leolo.nrinfo.model.Schedule schedule) {
        try {
            boolean operationResult = scheduleDao.deleteSchedule(schedule.getTrainUid(), schedule.getStartDate(), schedule.getEndDate());
            if (!operationResult) {
                log.warn("Unable to delete schedule {}, applicable from {} to {}", schedule.getTrainUid(), schedule.getStartDate(), schedule.getEndDate());
            } else {
                log.info("Deleted Schedule {}, applicable from {} to {}", schedule.getTrainUid(), schedule.getStartDate(), schedule.getEndDate());
            }
        } catch (SQLException e) {
            log.warn("Unable to delete schedule {}, applicable from {} to {} due to SQLException. This schedule may be stated.", schedule.getTrainUid(), schedule.getStartDate(), schedule.getEndDate());
        }
    }

    /**
     * Find the applicable schedule UUID for the given train and date
     *
     * <p>
     *     Common cause for not finding an applicable schedule:
     *     <ul>
     *         <li>This train does not run on that day</li>
     *         <li>The requested date is outside the running period of the train</li>
     *     </ul>
     * </p>
     * @param trainUID Train UID to look for the applicable schedule
     * @param date Date to look for the applicable schedule
     * @return The UUID of the applicable schedule, or <code>null</code> if there are no applicable schedule
     */
    public UUID getScheduleUUID(@NotNull String trainUID, @NotNull Date date) throws SQLException {
        log.debug("Getting schedule UUID for train UID {} for {}", trainUID, date);
        //Step 1: Look into cache
        UUID uuid = scheduleDao.checkScheduleCache(trainUID, date);
        if (uuid != null) {
            log.debug("Found schedule UUID {} for train {} on {}", uuid, trainUID, date);
            return uuid;
        }
        log.debug("No schedule found for train {} on {} found in cache. We need to dig deeper", trainUID, date);
        //Step 2: Look for the details
        return scheduleDao.findApplicableSchedule(trainUID, date);
    }

    public UUID getBaseScheduleUUID(@NotNull String trainUID, @NotNull Date date) throws SQLException {
        log.debug("Getting base schedule UUID for train UID {} for {}", trainUID, date);
        return scheduleDao.findBaseSchedule(trainUID, date);
    }

    public void forceRebuildCache(String trainUID, java.util.Date date) throws SQLException {
        scheduleDao.forceCacheRebuild(trainUID, date);
    }

    public org.leolo.nrinfo.model.Schedule getScheduleByUUID(UUID uuid) throws SQLException {
        return scheduleDao.getSchedule(uuid);
    }

    public String getTrainOperatorName(String atocCode) throws SQLException {
        if (atocCode == null) {
            return null;
        }
        if (atocCode.equalsIgnoreCase("ZZ")) {
            //This is a special case, ZZ are known to be shared by many freight operators
            return "Freight Service";
        }
        final String CACHE_KEY = String.format(Constants.CacheKey.OPERATOR_NAME_TEMPLATE, atocCode);
        if (genericCacheService.hasEntry(CACHE_KEY)) {
            return genericCacheService.getEntry(CACHE_KEY).toString();
        }
        String name = trainOperatorDao.getTrainOperatorName(atocCode);
        genericCacheService.addToCache(CACHE_KEY, name, 3600_000, GenericCacheService.CacheMode.FIXED_LIFETIME, false);
        return name;
    }

    public String getTimingLoad(String powerType, String timingLoad) {
        PowerType pt = PowerType.fromCode(powerType);
        if (timingLoad == null || pt == PowerType.UNKNOWN) {
            //We do not have information to answer
            return null;
        }
        if (pt == PowerType.DIESEL_ELECTRIC_MU || pt == PowerType.DIESEL_MECHANICAL_MU) {
            switch (timingLoad) {
                case "69":
                    return "Class 172";
                case "A":
                    return "Class 141 to 144";
                case "E":
                    return "Class 158, 168, 170 or 175";
                case "N":
                    return "Class 165/0";
                case "S":
                    return "Class 150, 153, 155, or 156";
                case "T":
                    return "Class 165/1 or 166";
                case "V":
                    return "Class 220 or 221";
                case "X":
                    return "Class 159";
                case "D1":
                case "D2":
                case "D3":
                    return "DMU";
                default:
                    try {
                        int clazz = Integer.parseInt(timingLoad);
                        if (clazz <= 999 && clazz >= 0) {
                            return "Class " + clazz;
                        }
                    } catch (NumberFormatException e) {
                        //Given is not a class number, this is not an error and we do not have to do anything
                    }
            }
        } else if (pt == PowerType.ELECTRIC_MU){
            //EMUs
            switch (timingLoad) {
                case "AT":
                    return "Accelerated Timings";
                case "E":
                    return "Class 458";
                case "0":
                    return "Class 380";
                case "506":
                    return "Class 350/1";
                default:
                    try {
                        int clazz = Integer.parseInt(timingLoad);
                        if (clazz <= 999 && clazz >= 0) {
                            return "Class " + clazz;
                        }
                    } catch (NumberFormatException e) {
                        //Given is not a class number, this is not an error and we do not have to do anything
                    }
            }
        } else if (pt == PowerType.DIESEL || pt == PowerType.ELECTRIC || pt == PowerType.ELECTRO_DIESEL){
            //Hauled train
            try {
                int load = Integer.parseInt(timingLoad);
                if (load <= 9999 && load >= 0) {
                    return load + " tonnes";
                }
            } catch (NumberFormatException e) {
                //Given is not a class number, this is not an error and we do not have to do anything
            }
        }
        //Returning null by default
        return null;
    }

    public String getTimingLoad(org.leolo.nrinfo.model.Schedule schedule) {
        return getTimingLoad(schedule.getPowerType(), schedule.getTimingLoad());
    }

    public List<ScheduleAssociation> getScheduleAssociation(String trainUID, java.util.Date date)  throws SQLException {
        List<ScheduleAssociation> associations = scheduleDao.getScheduleAssociation(trainUID, date);
        log.info("Initial search returned {} associations", associations.size());
        associations.sort(Comparator.comparing(
                ScheduleAssociation::getBaseUid, String.CASE_INSENSITIVE_ORDER
        ).thenComparing(
                ScheduleAssociation::getAssocUid, String.CASE_INSENSITIVE_ORDER
        ).thenComparing(
                ScheduleAssociation::getStpIndicator, String.CASE_INSENSITIVE_ORDER
        ).thenComparing(
                ScheduleAssociation::getAssocLocation
        ).thenComparing(
                ScheduleAssociation::getAssocType
        ).thenComparing(
                ScheduleAssociation::getStartDate
        ).thenComparing(
                ScheduleAssociation::getEndDate
        ));
        return associations;
    }

    public ScheduleAssociation getAssociation(List<ScheduleAssociation> list, String trainUid, String location) {
        return getAssociation(list, trainUid, location, 1);
    }

    public ScheduleAssociation getAssociation(List<ScheduleAssociation> list, String trainUid, String location, int instance) {
        if (trainUid == null || location == null) {
            return null;
        }
        if (list == null || list.isEmpty()) {
            return null;
        }
        if (instance <= 0) {
            instance = 1;
        }
        log.debug("Get association for {} {}-{}", trainUid, location, instance);
        for (ScheduleAssociation sa : list) {
            if (location.equalsIgnoreCase(sa.getAssocLocation())) {
                if (trainUid.equalsIgnoreCase(sa.getBaseUid())){
                    if (compareAssociationInstance(instance, sa.getBaseSuffix())) {
                        return sa;
                    }
                } else {
                    if (compareAssociationInstance(instance, sa.getAssocSuffix())) {
                        return sa;
                    }
                }
            }
        }
        return null;
    }

    private boolean compareAssociationInstance(int targetInstance, String dbInstance) {
        int numericDbInstance;
        if (dbInstance == null) {
            numericDbInstance = 1;
        } else {
            numericDbInstance = Integer.parseInt(dbInstance);
        }
        return targetInstance == numericDbInstance;
    }

    /**
     * Search train schedules that matches the search parameters
     * 
     * @param scheduleSearch search parameters
     * @return A list of train UUIDs that matches the search parameters
     * @throws SQLException When there are error searching trains
     * @deprecated Please use {@link #searchTrainScheduleForScheduleSearchResult(ScheduleSearch)}
     */
    @Deprecated
    public List<UUID> searchTrainSchedule(ScheduleSearch scheduleSearch) throws SQLException {
        Instant cacheDate = scheduleDao.getOldestCacheDate(scheduleSearch.getFromTime());
        Duration cacheAge = Duration.between(cacheDate, Instant.now());
        if (cacheAge.compareTo(Duration.ofDays(1)) > 0) {
            log.info("Cache is too old ({}), rebuilding them!", cacheAge);
            scheduleDao.cacheSchedule(scheduleSearch.getFromTime().toInstant());
        }
        List<UUID> uuidList = new ArrayList<>();
        for (Tuple2<UUID, Date> tuple: scheduleDao.searchTrainSchedule(scheduleSearch)) {
            uuidList.add(tuple._1);
        }
        return uuidList;
    }
    
    //This is an enhanced version of the deprecated searchTrainSchedule(ScheduleSearch)
    public List<ScheduleSearchResult> searchTrainScheduleForScheduleSearchResult(ScheduleSearch scheduleSearch) throws SQLException {
        log.debug("SDF: {}; SDT: {}",
                scheduleSearch.getFromTime().toInstant().atZone(Constants.DEFAULT_TIMEZONE).truncatedTo(ChronoUnit.DAYS),
                scheduleSearch.getToTime().toInstant().atZone(Constants.DEFAULT_TIMEZONE).truncatedTo(ChronoUnit.DAYS));
        if (
                scheduleSearch.getFromTime().toInstant().atZone(Constants.DEFAULT_TIMEZONE).truncatedTo(ChronoUnit.DAYS).equals(
                        scheduleSearch.getToTime().toInstant().atZone(Constants.DEFAULT_TIMEZONE).truncatedTo(ChronoUnit.DAYS)
                )) {
            log.debug("Search period is on same day, perform search directly");
            //Only on a single day, can do search directly
            return  doSearchTrainScheduleForScheduleSearchResult(scheduleSearch);
        } else {
            log.debug("Search period split into 2 days, we will also split it into 2 searches");
            //Need to split into 2 days
            List<ScheduleSearchResult> results = new ArrayList<>();
            Date fromDate = scheduleSearch.getFromTime();
            Date toDate = scheduleSearch.getToTime();
            ZonedDateTime toInstant = toDate.toInstant().atZone(Constants.DEFAULT_TIMEZONE).truncatedTo(ChronoUnit.DAYS);
            scheduleSearch.setToTime(Date.from(toInstant.plus(-1, ChronoUnit.MILLIS).toInstant()));
            //Part 1
            results.addAll(doSearchTrainScheduleForScheduleSearchResult(scheduleSearch));
            scheduleSearch.setFromTime(Date.from(toInstant.toInstant()));
            scheduleSearch.setToTime(toDate);
            //Part 2
            results.addAll(doSearchTrainScheduleForScheduleSearchResult(scheduleSearch));
            //Restore the "from time" which used in the response
            scheduleSearch.setFromTime(fromDate);
            return results;
        }
    }

    private List<ScheduleSearchResult> doSearchTrainScheduleForScheduleSearchResult(
            ScheduleSearch scheduleSearch
    ) throws SQLException {

        Instant cacheDate = scheduleDao.getOldestCacheDate(scheduleSearch.getFromTime());
        Duration cacheAge = Duration.between(cacheDate, Instant.now());
        //We should rebuild cache daily, we check add 10 minutes to the rebuild check to avoid rebuilding them multiple times
        if (cacheAge.compareTo(Duration.ofDays(1).plus(10, ChronoUnit.MINUTES)) > 0) {
            log.info("Cache is too old ({}), rebuilding them!", cacheAge);
            scheduleDao.cacheSchedule(scheduleSearch.getFromTime().toInstant());
        }
        //Get a list of matching UUIDs first
        List<Tuple2<UUID, Date>> matchingScheduleUUIDs = new ArrayList<>();
        log.debug("Depart same day");
        matchingScheduleUUIDs.addAll(scheduleDao.searchTrainSchedule(scheduleSearch, Constants.SQLTypes.DATE_ADJUSTED_DURATION_BASE));
        log.debug("Depart on day before");
        matchingScheduleUUIDs.addAll(scheduleDao.searchTrainSchedule(scheduleSearch, Constants.SQLTypes.DATE_ADJUSTED_DURATION_MIUS_DAY));
        List<ScheduleSearchResult> searchResult = new ArrayList<>();
        HashSet<String> searchedLocations = new HashSet<>();
        HashSet<String> otherLocations = new HashSet<>();
        if (scheduleSearch.getLocation() != null) {
            searchedLocations.addAll(tiplocService.getGroupMembers(scheduleSearch.getLocation()));
        }
        searchedLocations.add(scheduleSearch.getLocation());
        log.debug("Expanded locations: {}", searchedLocations);
        if (scheduleSearch.getPreviousVia() != null) {
            otherLocations.addAll(tiplocService.getGroupMembers(scheduleSearch.getPreviousVia()));
            otherLocations.add(scheduleSearch.getPreviousVia());
        }
        if (scheduleSearch.getWillGoVia() != null) {
            otherLocations.addAll(tiplocService.getGroupMembers(scheduleSearch.getWillGoVia()));
            otherLocations.add(scheduleSearch.getWillGoVia());
        }
        //Step 1: get the matching schedule
        for (Tuple2<UUID, Date> matchingEntry: matchingScheduleUUIDs) {
            UUID uuid = matchingEntry._1;
            Date scheduleDate = matchingEntry._2;
            ScheduleSearchResult scheduleSearchResult = new ScheduleSearchResult();
            org.leolo.nrinfo.model.Schedule schedule = getScheduleByUUID(uuid);
//            log.debug("Parsing schedule {}", uuid);
            org.leolo.nrinfo.model.Schedule baseSchedule = null;
            scheduleSearchResult.setSummary(fillSummary(schedule, scheduleDate));
            scheduleSearchResult.getSummary().setStpIndicator(schedule.getStpIndicator());
            if ("C".equalsIgnoreCase(schedule.getStpIndicator())) {
                //This is a cancellation, we want to include the base schedule
                log.debug("Schedule is cancelled, will use base schedule information for basic fields");
                baseSchedule = getScheduleByUUID(getBaseScheduleUUID(schedule.getTrainUid(), scheduleDate));
                scheduleSearchResult.setBaseSchedule(fillSummary(baseSchedule, scheduleDate));
            }
            int matchedLocations = 0;
            for (ScheduleDetail sd: schedule.getDetailList()) {
                if (otherLocations.contains(sd.getLocation())) {
                    scheduleSearchResult.getOtherDetails().add(fillEntryInfo(sd, scheduleDate));
                }
            }
            for (ScheduleDetail sd: schedule.getDetailList()) {
                if(searchedLocations.contains(sd.getLocation())) {
                    matchedLocations++;
                    ScheduleSearchResult clonedSearchResult = (ScheduleSearchResult) scheduleSearchResult.clone();
                    clonedSearchResult.setDetail(fillEntryInfo(sd, scheduleDate));
                    searchResult.add(clonedSearchResult);
//                    log.debug("Adding entry to the list - {}", sd.getLocation());
                }
            }
            if (matchedLocations == 0) {
                log.warn("No matches found for {}", uuid);
            }
        }
        //Step 2: Sort them!
        //TODO: Decide which one to use
        searchResult.sort(ScheduleSearchResult.SORT_BY_DEPARTURE_TIME);
        //Step 3: Re-filter the time
        List<ScheduleSearchResult> filteredSearchResults = new ArrayList<>();
        for (ScheduleSearchResult sr: searchResult) {
            LocalTime nominalTime;
            //TODO: Decide which one to use
            nominalTime = sr.getNominalTime(ScheduleSearchResult.NominalTimeMode.DEPARTURE);
            if (
                    (nominalTime.isAfter(scheduleSearch.getFromLocalTime()) && nominalTime.isBefore(scheduleSearch.getToLocalTime())) ||
                            nominalTime.equals(scheduleSearch.getFromLocalTime()) || nominalTime.equals(scheduleSearch.getToLocalTime())
            ) {
                filteredSearchResults.add(sr);
            }
        }
        return filteredSearchResults;
    }

    public TrainScheduleSummary fillSummary(org.leolo.nrinfo.model.Schedule schedule) throws SQLException {
        return fillSummary(schedule, JSON_DIFF_TIME_FORMATTER);
    }

    public TrainScheduleSummary fillSummary(org.leolo.nrinfo.model.Schedule schedule, ScheduleDiffTimeFormatter formatter) throws SQLException {
        TrainScheduleSummary trainSchedule = new TrainScheduleSummary();
        TreeSet<String> tiplocs = new TreeSet<>();
        for (ScheduleDetail sd: schedule.getDetailList()) {
            tiplocs.add(sd.getLocation());
        }
        Map<String, Tiploc> locations = tiplocService.getTiplocsByTiplocCodes(tiplocs);
        trainSchedule.setTrainUid(schedule.getTrainUid());
        trainSchedule.setTrainOperator(getTrainOperatorName(schedule.getOperator()));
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
                trainSchedule.setDepartureTime(formatter.formatTime(firstLocation.getDepartureTime()));
            } else {
                trainSchedule.setDepartureTime(formatter.formatTime(firstLocation.getPublicDepartureTime()));
            }
            if (lastLocation.getPublicArrivalTime() == null) {
                trainSchedule.setArrivalTime(formatter.formatTime(lastLocation.getArrivalTime()));
            } else {
                trainSchedule.setArrivalTime(formatter.formatTime(lastLocation.getPublicArrivalTime()));
            }
        }
        trainSchedule.setSignalHeadcode(schedule.getSignalHeadcode());
        return trainSchedule;
    }

    public TrainScheduleSummary fillSummary(org.leolo.nrinfo.model.Schedule schedule, Date parsedDate) throws SQLException {
        TrainScheduleSummary trainSchedule = new TrainScheduleSummary();
        TreeSet<String> tiplocs = new TreeSet<>();
        for (ScheduleDetail sd: schedule.getDetailList()) {
            tiplocs.add(sd.getLocation());
        }
        Map<String, Tiploc> locations = tiplocService.getTiplocsByTiplocCodes(tiplocs);
        trainSchedule.setTrainUid(schedule.getTrainUid());


        if (schedule.getOperator()==null) {
            //Try to get it from base schedule
            org.leolo.nrinfo.model.Schedule baseSchedule = null;
            baseSchedule = getScheduleByUUID(getBaseScheduleUUID(schedule.getTrainUid(), parsedDate));

            if (baseSchedule == null || baseSchedule.getOperator() == null) {
                trainSchedule.setTrainOperator("Unknown");
            } else {
                log.debug("No TOC info for applicable schedule but found operator {} in base schedule", baseSchedule.getOperator());
                trainSchedule.setTrainOperator(getTrainOperatorName(baseSchedule.getOperator()));
            }
        } else {
            trainSchedule.setTrainOperator(getTrainOperatorName(schedule.getOperator()));
        }
        trainSchedule.setTrainType(TrainCategory.getTrainCategory(schedule.getTrainCategory()).getDisplayName());
        trainSchedule.setScheduleDate(new SimpleDateFormat("yyyy-MM-dd").format(parsedDate));
        DummyDurationFormatter fullTime = new DummyDurationFormatter();
        if (!tiplocs.isEmpty()) {
            ScheduleDetail firstLocation = schedule.getDetailList().getFirst();
            ScheduleDetail lastLocation = schedule.getDetailList().getLast();
            trainSchedule.setOrigin(locations.get(firstLocation.getLocation()).getTiplocCode());
            trainSchedule.setDestination(locations.get(lastLocation.getLocation()).getTiplocCode());
            trainSchedule.setOriginDisplayName(tiplocService.getDisplayNameByTiplocCode(trainSchedule.getOrigin()));
            trainSchedule.setDestinationDisplayName(tiplocService.getDisplayNameByTiplocCode(trainSchedule.getDestination()));
            if (firstLocation.getPublicDepartureTime() == null) {
                trainSchedule.setDepartureTime(fullTime.format(firstLocation.getDepartureTime(),parsedDate));
            } else {
                trainSchedule.setDepartureTime(fullTime.format(firstLocation.getPublicDepartureTime(),parsedDate));
            }
            if (lastLocation.getPublicArrivalTime() == null) {
                trainSchedule.setArrivalTime(fullTime.format(lastLocation.getArrivalTime(),parsedDate));
            } else {
                trainSchedule.setArrivalTime(fullTime.format(lastLocation.getPublicArrivalTime(),parsedDate));
            }
        }
        trainSchedule.setSignalHeadcode(schedule.getSignalHeadcode());
        return trainSchedule;
    }

    public TrainScheduleEntry fillEntryInfo(ScheduleDetail detail, Date scheduleDate) {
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
        entry.setWttArrivalTime(CommonUtil.formatTime(scheduleDate, detail.getArrivalTime(), true));
        entry.setWttPassTime(CommonUtil.formatTime(scheduleDate, detail.getPassTime(), true));
        entry.setWttDepartureTime(CommonUtil.formatTime(scheduleDate, detail.getDepartureTime(), true));
        entry.setGbttArrivalTime(CommonUtil.formatTime(scheduleDate, detail.getPublicArrivalTime(), true));
        entry.setGbttDepartureTime(CommonUtil.formatTime(scheduleDate, detail.getPublicDepartureTime(), true));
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

    public ScheduleDiff getScheduleDifference(UUID base, UUID other, ScheduleDiffTimeFormatter formatter) throws SQLException {
        if (base == null || other == null) {
            throw new NullPointerException();
        }
        ScheduleDiff diff = new ScheduleDiff();
        org.leolo.nrinfo.model.Schedule baseSchedule;
        org.leolo.nrinfo.model.Schedule overlaySchedule;
        baseSchedule = getScheduleByUUID(base);
        overlaySchedule = getScheduleByUUID(other);
        if (baseSchedule == null || overlaySchedule == null) {
            log.warn("No schedule found for base or overlay");
            throw new NullPointerException();
        }
        diff.setBaseSummary(fillSummary(baseSchedule, WEB_DIFF_TIME_FORMATTER));
        diff.setOtherSummary(fillSummary(overlaySchedule, WEB_DIFF_TIME_FORMATTER));
        List<String> basePoints = getTimingPoints(baseSchedule);
        List<String> overlayPoints = getTimingPoints(overlaySchedule);
        if (basePoints.equals(overlayPoints)) {
            log.debug("They have same list of timing points");
            //We can do this in a simple way
            for (int i=0; i<basePoints.size() && i<overlayPoints.size(); i++) {
                ScheduleDiffEntry scheduleDiffEntry = new ScheduleDiffEntry();
                ScheduleDetail baseEntry = baseSchedule.getDetailList().get(i);
                ScheduleDetail overlayEntry = overlaySchedule.getDetailList().get(i);
                Tiploc tiploc = tiplocService.getTiplocByTiplocCode(baseEntry.getLocation());
                if (tiploc == null) {
                    log.warn("No tiploc record found for location {}", baseEntry.getLocation());
                } else {
                    scheduleDiffEntry.setTiplocCode(tiploc.getTiplocCode());
                    scheduleDiffEntry.setLocationName(tiploc.getDescription());
                    scheduleDiffEntry.setCrsCode(tiploc.getCrsCode());
                    scheduleDiffEntry.setDisplayName(tiplocService.getDisplayNameByTiplocCode(tiploc.getTiplocCode()));
                }
                scheduleDiffEntry.setBaseDetail(fillEntryDiffEntryDetail(baseEntry, formatter));
                scheduleDiffEntry.setOtherDetail(fillEntryDiffEntryDetail(overlayEntry, formatter));
                diff.getLocations().add(scheduleDiffEntry);
            }
        } else {
            List<String> mergedList = CommonUtil.mergeList(basePoints, overlayPoints);
            int baseIdx = 0;
            int overlayIdx = 0;
            for (String tiplocCode : mergedList) {
                ScheduleDiffEntry scheduleDiffEntry = new ScheduleDiffEntry();
                ScheduleDetail baseEntry = getDetailEntryIfMatch(baseSchedule.getDetailList(), baseIdx, tiplocCode);
                ScheduleDetail overlayEntry = getDetailEntryIfMatch(overlaySchedule.getDetailList(), overlayIdx, tiplocCode);
                if (baseEntry != null) {
                    Tiploc tiploc = tiplocService.getTiplocByTiplocCode(baseEntry.getLocation());
                    if (tiploc == null) {
                        log.warn("No tiploc record found for location {}", baseEntry.getLocation());
                    } else {
                        scheduleDiffEntry.setTiplocCode(tiploc.getTiplocCode());
                        scheduleDiffEntry.setLocationName(tiploc.getDescription());
                        scheduleDiffEntry.setCrsCode(tiploc.getCrsCode());
                        scheduleDiffEntry.setDisplayName(tiplocService.getDisplayNameByTiplocCode(tiploc.getTiplocCode()));
                    }
                    scheduleDiffEntry.setBaseDetail(fillEntryDiffEntryDetail(baseEntry, formatter));
                    baseIdx++;
                }
                if (overlayEntry != null) {
                    overlayIdx++;
                    scheduleDiffEntry.setOtherDetail(fillEntryDiffEntryDetail(overlayEntry, formatter));
                    if (baseEntry == null) {
                        Tiploc tiploc = tiplocService.getTiplocByTiplocCode(overlayEntry.getLocation());
                        if (tiploc == null) {
                            log.warn("No tiploc record found for location {}", overlayEntry.getLocation());
                        } else {
                            scheduleDiffEntry.setTiplocCode(tiploc.getTiplocCode());
                            scheduleDiffEntry.setLocationName(tiploc.getDescription());
                            scheduleDiffEntry.setCrsCode(tiploc.getCrsCode());
                            scheduleDiffEntry.setDisplayName(tiplocService.getDisplayNameByTiplocCode(tiploc.getTiplocCode()));
                        }
                    }
                }
                diff.getLocations().add(scheduleDiffEntry);
            }
        }
        return diff;
    }

    private ScheduleDetail getDetailEntryIfMatch(List<ScheduleDetail> list, int idx, String tiplocCode) {
        if (idx >= list.size()) {
            return null;
        }
        ScheduleDetail detail = list.get(idx);
        if (detail.getLocation().equals(tiplocCode)) {
            return detail;
        }
        return null;
    }

    private List<String> getTimingPoints(org.leolo.nrinfo.model.Schedule schedule) {
        if (schedule == null || schedule.getDetailList() == null) {
            return new ArrayList<>(0);
        }
        List<String> list = new ArrayList<>(schedule.getDetailList().size());
        for (ScheduleDetail detail : schedule.getDetailList()) {
            list.add(detail.getLocation());
        }
        return list;
    }

    private ScheduleDiffEntry.EntryDetail fillEntryDiffEntryDetail(ScheduleDetail detail, ScheduleDiffTimeFormatter formatter) {
        ScheduleDiffEntry.EntryDetail diffEntry = new ScheduleDiffEntry.EntryDetail();

        //WTT
        diffEntry.setWttArrivalTime(formatter.formatTime(detail.getArrivalTime()));
        diffEntry.setWttPassTime(formatter.formatTime(detail.getPassTime()));
        diffEntry.setWttDepartureTime(formatter.formatTime(detail.getDepartureTime()));
        //GBTT
        diffEntry.setGbttArrivalTime(formatter.formatTime(detail.getPublicArrivalTime()));
        diffEntry.setGbttDepartureTime(formatter.formatTime(detail.getPublicDepartureTime()));

        //Line/Path
        diffEntry.setPath(detail.getPath());
        diffEntry.setPlatform(detail.getPlatform());
        diffEntry.setLine(detail.getLine());

        //Allowance
        diffEntry.setEngineeringAllowance(formatter.formatAllowance(detail.getEngineeringAllowance()));
        diffEntry.setPathingAllowance(formatter.formatAllowance(detail.getPathingAllowance()));
        diffEntry.setPerformanceAllowance(formatter.formatAllowance(detail.getPerformanceAllowance()));


        return diffEntry;
    }

    public static interface ScheduleDiffTimeFormatter {

        String formatTime(Duration duration);
        String formatAllowance(Duration duration);

    }

    public static final ScheduleDiffTimeFormatter JSON_DIFF_TIME_FORMATTER = new ScheduleDiffTimeFormatter() {
        @Override
        public String formatTime(Duration duration) {
            return CommonUtil.formatTime(duration, true);
        }

        @Override
        public String formatAllowance(Duration duration) {
            return CommonUtil.formatTime(duration, false);
        }
    };

    public static final ScheduleDiffTimeFormatter WEB_DIFF_TIME_FORMATTER = new ScheduleDiffTimeFormatter() {
        @Override
        public String formatTime(Duration duration) {
            return DateUtil.formatScheduleTime(duration);
        }

        @Override
        public String formatAllowance(Duration duration) {
            if (duration == null) {
                return "";
            }
            return String.format("%s%s", duration.toMinutes()>0?duration.toMinutes():"", duration.toSecondsPart()==0?"":"½");
        }
    };
}
