package org.leolo.nrinfo.dto.external.dft;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
public class RailReplacementBusLastUpdateTime {

    @JsonProperty("lastUpdatedUtc") private Instant lastUpdate;

}
