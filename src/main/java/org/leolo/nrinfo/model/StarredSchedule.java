package org.leolo.nrinfo.model;

import lombok.Getter;
import lombok.Setter;
import org.leolo.nrinfo.util.CommonUtil;
import org.leolo.nrinfo.util.DateUtil;
import org.leolo.nrinfo.util.ScheduleUtil;

import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Getter
@Setter
public class StarredSchedule {
    private UUID scheduleUUID;
    private Date scheduleDate;
    private Schedule schedule;
    private Map<String, String> stationMap = new HashMap<String, String>();


    public StarredSchedule(UUID scheduleUUID, Date scheduleDate) {
        this.scheduleUUID = scheduleUUID;
        this.scheduleDate = new Date(scheduleDate.getTime());
    }

    public ScheduleDetail getOriginDetail() {
        if (schedule == null || schedule.getDetailList() == null || schedule.getDetailList().isEmpty()) {
            return null;
        }
        return schedule.getDetailList().getFirst();
    }

    public ScheduleDetail getDestinationDetail() {
        if (schedule == null || schedule.getDetailList() == null || schedule.getDetailList().isEmpty()) {
            return null;
        }
        return schedule.getDetailList().getLast();
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof StarredSchedule that)) return false;
        return Objects.equals(scheduleUUID, that.scheduleUUID) && Objects.equals(scheduleDate, that.scheduleDate) && Objects.equals(schedule, that.schedule);
    }

    @Override
    public int hashCode() {
        return Objects.hash(scheduleUUID, scheduleDate);
    }

    public String getHash() {
        return String.format("%08x", hashCode());
    }

    public String getFormattedDate() {
        if (scheduleDate == null) {
            return "";
        }
        return new SimpleDateFormat("yyyy-MM-dd").format(scheduleDate);
    }

    public String getDayDiff() {
        if (scheduleDate == null) {
            return "";
        }
        Duration duration = Duration.between(
                Instant.now().truncatedTo(ChronoUnit.DAYS),
                scheduleDate.toInstant().truncatedTo(ChronoUnit.DAYS)
        );
        if (duration.isZero()) {
            return "Today";
        }
        return DateUtil.formatFullDuration(
                duration,
                ChronoUnit.DAYS
        );
    }

    public String getOriginName() {
        if (schedule == null || schedule.getDetailList() == null || schedule.getDetailList().isEmpty()) {
            return null;
        }
        return stationMap.get(schedule.getDetailList().getFirst().getLocation());
    }

    public String getDestinationName() {
        if (schedule == null || schedule.getDetailList() == null || schedule.getDetailList().isEmpty()) {
            return null;
        }
        return stationMap.get(schedule.getDetailList().getLast().getLocation());
    }

    public String getOriginDepartureTime() {
        if (schedule == null || schedule.getDetailList() == null || schedule.getDetailList().isEmpty()) {
            return null;
        }
        ScheduleDetail scheduleDetail = schedule.getDetailList().getFirst();
        return DateUtil.formatScheduleTime(
                CommonUtil.coalesce(
                        scheduleDetail.getPublicDepartureTime(),
                        scheduleDetail.getDepartureTime()
                )
        );
    }

    public String getDestinationArrivalTime() {
        if (schedule == null || schedule.getDetailList() == null || schedule.getDetailList().isEmpty()) {
            return null;
        }
        ScheduleDetail scheduleDetail = schedule.getDetailList().getLast();
        return DateUtil.formatScheduleTime(
                CommonUtil.coalesce(
                        scheduleDetail.getPublicArrivalTime(),
                        scheduleDetail.getArrivalTime()
                )
        );
    }
}
