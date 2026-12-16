package org.leolo.nrinfo.cron;

import org.leolo.nrinfo.job.NetworkRailScheduleImportJob;
import org.leolo.nrinfo.job.ScheduleCacheJob;
import org.leolo.nrinfo.job.SchedulePruneJob;
import org.leolo.nrinfo.model.JobRecord;
import org.leolo.nrinfo.service.ConfigurationService;
import org.leolo.nrinfo.service.JobService;
import org.leolo.nrinfo.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

@Service
public class ScheduleCronJobs {

    private Logger log = LoggerFactory.getLogger(ScheduleCronJobs.class);

    @Autowired
    private ApplicationContext applicationContext;
    @Autowired
    private JobService jobService;
    @Autowired
    private UserService userService;
    @Autowired
    private ConfigurationService configurationService;
    

    @Scheduled(cron = "0 40 3 * * *")
    public void scheduleCronJobs() {
        scheduleCronJobs(false);
    }

    public void scheduleCronJobs(boolean rebuildCache) {
        NetworkRailScheduleImportJob job = applicationContext.getBean(NetworkRailScheduleImportJob.class);
        job.setJobOwner(userService.getUserByUsername(configurationService.getString("system_job_runner")).getUserId());
        String url = String.format(NetworkRailScheduleImportJob.DIFF_URL, new SimpleDateFormat("EEE").format(new Date()).toLowerCase());
        log.info("Job url: {}", url);
        job.setUrl(url);
        job.setRebuildCache(rebuildCache);
        jobService.queueJob(job);
    }

    @Scheduled(cron = "30 0 5 * * *")
    public void buildCache(){
        ScheduleCacheJob job = applicationContext.getBean(ScheduleCacheJob.class);
        job.setJobOwner(userService.getUserByUsername(configurationService.getString("system_job_runner")).getUserId());
        jobService.queueJob(job);
    }

    @Scheduled(cron = "0 30 0 * * *")
    public void pruneSchedule() {
        SchedulePruneJob job = applicationContext.getBean(SchedulePruneJob.class);
        job.setJobOwner(userService.getUserByUsername(configurationService.getString("system_job_runner")).getUserId());
        jobService.queueJob(job);
    }


    @Scheduled(initialDelay = 120_000, fixedDelay = Long.MAX_VALUE)
    public void runMissedJobs() {
        log.info("Checking if there are missed jobs...");
        //Check build cache
        JobRecord buildCacheRecord = jobService.getLastSuccessRunTime(ScheduleCacheJob.class);
        if (buildCacheRecord != null) {
            Duration deltaT = Duration.between(buildCacheRecord.getFinishedTime().toInstant(), Instant.now());
            log.debug("Last cache build was finished {} ago", deltaT);
            if (deltaT.compareTo(Duration.ofHours(12)) > 0) {
                log.warn("Cache build missed. Triggering it");
                buildCache();
            }
        } else {
            log.info("Cache never built, triggering it");
            buildCache();
        }
        //Check schedule Import
        JobRecord scheduleImportRecord = jobService.getLastSuccessRunTime(NetworkRailScheduleImportJob.class);
        if (buildCacheRecord != null) {
            Duration deltaT = Duration.between(scheduleImportRecord.getFinishedTime().toInstant(), Instant.now());
            log.debug("Last partial schedule update was finished {} ago", deltaT);
            if (deltaT.compareTo(Duration.ofDays(1)) > 0) {
                scheduleCronJobs(true);
            }
        } else {
            scheduleCronJobs(true);
        }
    }

}
