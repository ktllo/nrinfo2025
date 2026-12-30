package org.leolo.nrinfo.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class ReplacementBusStop {
    private String atcoCode;

    private String commonName;
    private String description;
    private String street;

    private String nptgRef;
    private String gridType;

    private int easting;
    private int northing;

    private double longitude;
    private double latitude;

    private String stopType;
    private String crsRef;
    private String sfoCode;
    private String markedStopAtocCode;
}
