package org.leolo.nrinfo.dto.response.stoppoint;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ReplacementBusStop {

    private String commonName;
    private String description;
    private String streetName;

    private String atocCode;

    private Double latitude;
    private Double longitude;


    public static ReplacementBusStop convertFromModel(org.leolo.nrinfo.model.ReplacementBusStop replacementBusStop) {
        ReplacementBusStop dto = new ReplacementBusStop();
        dto.commonName = replacementBusStop.getCommonName();
        dto.description = replacementBusStop.getDescription();
        dto.streetName = replacementBusStop.getStreet();
        dto.atocCode = replacementBusStop.getMarkedStopAtocCode();
        dto.latitude = replacementBusStop.getLatitude() == 0? null: replacementBusStop.getLatitude();
        dto.longitude = replacementBusStop.getLongitude() == 0? null: replacementBusStop.getLongitude();
        return dto;
    }
}
