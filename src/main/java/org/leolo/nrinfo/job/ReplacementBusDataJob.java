package org.leolo.nrinfo.job;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.leolo.nrinfo.Constants;
import org.leolo.nrinfo.dao.ReplacementBusStopDao;
import org.leolo.nrinfo.dto.external.dft.*;
import org.leolo.nrinfo.enums.JobMessageType;
import org.leolo.nrinfo.service.ConfigurationService;
import org.leolo.nrinfo.service.JobService;
import org.leolo.nrinfo.service.KeyValueStorageService;
import org.leolo.nrinfo.util.HttpRequestUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;

@Component
@Scope("prototype")
public class ReplacementBusDataJob extends AbstractJob {

    public static final String RRL_ENDPOINT_URL = "https://rrl.api.dft.gov.uk";
    public static final String RRL_DOWNLOAD_ENDPOINT_URL = "/v1/rail-replacement/stops/download";

    public static final String RRL_LAST_UPDATE_ENDPOINT_URL = "/v1/rail-replacement/stops/last-updated";

    private static final Logger log = LoggerFactory.getLogger(ReplacementBusDataJob.class);

    @Autowired
    private KeyValueStorageService keyValueStorageService;

    @Autowired
    private JobService jobService;

    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private ReplacementBusStopDao replacementBusStopDao;
    @Autowired
    private ConfigurationService configurationService;

    @Override
    public void run() {
        try {
            log.info("Starting replacement bus data job");
            Instant lastUpdatedTime = keyValueStorageService.getInstant(Constants.KeyValueStorageKeys.RPL_LAST_UPDATE);
            log.debug("Going to check last finished time via API");
            Instant apiLastUpdate = getLastFinishedTime();
            if (
                    lastUpdatedTime != null &&
                    configurationService.getBoolean(Constants.Configuration.FORCE_REPLACEMENT_BUS_JOB_DOWNLOAD, false)
            ) {
                if (Duration.between(lastUpdatedTime, apiLastUpdate).toSeconds() < 60) {
                    log.info("Data not updated. Skipping update");
                    return;
                }
            }
            RailReplacementBusDownloadLink downloadLink = getDownloadLink("json");
            String downloadedFile = HttpRequestUtil.sendSimpleRequest(downloadLink.getDownloadUrl());
            log.info("Downloaded file size: {}", downloadedFile.length());
            RailReplacementLocation location = objectMapper.readValue(downloadedFile, RailReplacementLocationFilePackage.class).getLocation();
            log.info("Entry count: {}", location.getStopPoints().size());
            for (RailReplacementStopPoint stopPoint : location.getStopPoints()) {
                replacementBusStopDao.upsertDto(stopPoint);
            }
            keyValueStorageService.saveInstant(Constants.KeyValueStorageKeys.RPL_LAST_UPDATE, apiLastUpdate);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            jobService.writeMessage(this, "Job failed to run - %s".formatted(e.getMessage()), JobMessageType.EXCEPTION);
        }
    }

    private Instant getLastFinishedTime() throws IOException {
        String url = RRL_ENDPOINT_URL + RRL_LAST_UPDATE_ENDPOINT_URL;
        log.debug("Last update URL : {}", url);
        String response = HttpRequestUtil.sendSimpleRequest(url);
        log.debug("Response : {}", response);
        RailReplacementBusLastUpdateTime lut = objectMapper.readValue(response, RailReplacementBusLastUpdateTime.class);
        return lut.getLastUpdate();
    }

    private RailReplacementBusDownloadLink getDownloadLink(String format) throws IOException {
        String url = RRL_ENDPOINT_URL + RRL_DOWNLOAD_ENDPOINT_URL + "?format=" + format;
        log.debug("Download URL : {}", url);
        String response = HttpRequestUtil.sendSimpleRequest(url);
        return objectMapper.readValue(response, RailReplacementBusDownloadLink.class);
    }

}
