package org.leolo.nrinfo.service;

import org.leolo.nrinfo.Constants;
import org.leolo.nrinfo.dao.ScheduleDao;
import org.leolo.nrinfo.exception.OperationNotPermittedException;
import org.leolo.nrinfo.model.Schedule;
import org.leolo.nrinfo.model.StarredSchedule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.*;

@Service
public class UserScheduleService {

    @Autowired private CurrentUserService currentUserService;
    @Autowired private ScheduleDao scheduleDao;
    @Autowired private UserAttributeService userAttributeService;
    @Autowired private TiplocService tiplocService;

    private Logger logger = LoggerFactory.getLogger(UserScheduleService.class);
    @Autowired
    private ScheduleService scheduleService;

    public int getUserStarredScheduleCount() {
        try {
            int count = scheduleDao.getUserStarredScheduleCount(currentUserService.getUserId());
            logger.debug("getUserStarredScheduleCount for user {} count: {}", currentUserService.getUserId(), count);
            return count;
        } catch (SQLException e) {
            logger.error(e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }

    public boolean isScheduleStarred(Schedule schedule, Date scheduleDate) {
        return isScheduleStarred(schedule.getScheduleUuid(), scheduleDate);
    }

    public boolean isScheduleStarred(UUID uuid, Date scheduleDate) {
        try {
            return scheduleDao.isScheduleStarred(currentUserService.getUserId(), uuid, scheduleDate);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void starSchedule(UUID scheduleUUID, Date scheduleDate) {
        if (!currentUserService.isAuthenticated()) {
            throw new OperationNotPermittedException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
        //Check is max count exceeded
        int maxStar = userAttributeService.getInt(Constants.UserAttributes.MAX_STARRED_SCHEDULE, 0);
        logger.debug("maxStar: {}", maxStar);
        if (maxStar == 0 || (maxStar > 0 && maxStar <= getUserStarredScheduleCount())) {
            throw new OperationNotPermittedException(HttpStatus.CONFLICT, "You have starred too many schedules");
        }
        try {
            scheduleDao.starSchedule(currentUserService.getUserId(), scheduleUUID, scheduleDate);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void unstarSchedule(UUID scheduleUUID, Date scheduleDate) {
        if (!currentUserService.isAuthenticated()) {
            throw new OperationNotPermittedException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
        try {
            scheduleDao.unstarSchedule(currentUserService.getUserId(), scheduleUUID, scheduleDate);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public static final Comparator<StarredSchedule> DEFAULT_STARRED_SCHEDULE_COMPARATOR = Comparator
            .comparing(StarredSchedule::getScheduleDate)
            .thenComparing(StarredSchedule::getOriginDepartureTime)
            .thenComparing(StarredSchedule::getOriginName)
            .thenComparing(StarredSchedule::getDestinationArrivalTime)
            .thenComparing(StarredSchedule::getDestinationName)
            .thenComparing(StarredSchedule::getScheduleUUID);

    public List<StarredSchedule> getStarredSchedules(Comparator<StarredSchedule> sorter) {
        List<StarredSchedule> starredSchedules = _getStarredSchedules();
        if (starredSchedules == null || starredSchedules.isEmpty()) {
            return starredSchedules;
        }
        if (sorter == null) {
            sorter = DEFAULT_STARRED_SCHEDULE_COMPARATOR;
        }
        starredSchedules.sort(sorter);
        return starredSchedules;
    }

    public List<StarredSchedule> getStarredSchedules() {
        return getStarredSchedules(DEFAULT_STARRED_SCHEDULE_COMPARATOR);
    }

    private List<StarredSchedule> _getStarredSchedules() {
        if (!currentUserService.isAuthenticated()) {
            throw new OperationNotPermittedException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
        List<StarredSchedule> scheduleUUIDs = null;
        try {
            scheduleUUIDs = scheduleDao.getStarredSchedulesByUserId(currentUserService.getUserId());
            Map<UUID, Schedule> scheduleMap = new HashMap<>();
            for (StarredSchedule starredSchedule : scheduleUUIDs) {
                if (scheduleMap.containsKey(starredSchedule.getScheduleUUID())) {
                    starredSchedule.setSchedule(scheduleMap.get(starredSchedule.getScheduleUUID()));
                } else {
                    Schedule schedule = scheduleService.getScheduleByUUID(starredSchedule.getScheduleUUID());
                    starredSchedule.setSchedule(schedule);
                    scheduleMap.put(starredSchedule.getScheduleUUID(), schedule);
                }
                if (!starredSchedule.getStationMap().containsKey(starredSchedule.getOriginDetail().getLocation())) {
                    starredSchedule.getStationMap().put(
                            starredSchedule.getOriginDetail().getLocation(),
                            tiplocService.getDisplayNameByTiplocCode(starredSchedule.getOriginDetail().getLocation())
                    );
                }
                if (!starredSchedule.getStationMap().containsKey(starredSchedule.getDestinationDetail().getLocation())) {
                    starredSchedule.getStationMap().put(
                            starredSchedule.getDestinationDetail().getLocation(),
                            tiplocService.getDisplayNameByTiplocCode(starredSchedule.getDestinationDetail().getLocation())
                    );
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        return scheduleUUIDs;
    }
}
