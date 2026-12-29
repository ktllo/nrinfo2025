package org.leolo.nrinfo.dto.external.dft;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDateTime;

@Getter
@Setter
public class RailReplacementStopPoint {

    @JsonProperty("CreationDateTime") private LocalDateTime creationDateTime;
    @JsonProperty("ModificationDateTime") private LocalDateTime modificationDateTime;

    @JsonProperty("Modification") private String modification;
    @JsonProperty("RevisionNumber") private int revisionNumber;
    @JsonProperty("AtcoCode") private String atcoCode;

    private String commonName;
    private String description;
    private String street;

    private String nptgRef;
    private String gridType;
    private Integer easting;
    private Integer northing;
    private Double longitude;
    private Double latitude;

    private String stopType;
    private String crsRef;
    private String sfoCode;
    private String markedStopAtocCode;



    @JsonProperty("Descriptor")
    public void unpackDescriptor(JsonNode descriptor) {
        commonName = descriptor.path("CommonName").asText(null);
        street = descriptor.path("Street").asText(null);
        description = descriptor.path("Description").asText(null);
    }

    @JsonProperty("Place")
    public void unpackPlace(JsonNode place) {
        nptgRef = place.path("Location").asText(null);
        gridType = place.path("Location").path("Translation").path("GridType").asText(null);
        easting = place.path("Location").path("Translation").path("Easting").asInt(0);
        northing = place.path("Location").path("Translation").path("Northing").asInt(0);
        longitude = place.path("Location").path("Translation").path("Longitude").asDouble(0);
        latitude = place.path("Location").path("Translation").path("Latitude").asDouble(0);
    }

    @JsonProperty("StopClassification")
    public void unpackStopClassification(JsonNode stopClassification) {
        stopType = stopClassification.path("StopType").asText(null);
        crsRef = stopClassification.path("RailReplacement").path("CrsRef").asText(null);
        sfoCode = stopClassification.path("RailReplacement").path("SFOCode").asText(null);
        markedStopAtocCode = stopClassification.path("RailReplacement").path("MarkedStopAtcoCode").asText(null);
    }
}
