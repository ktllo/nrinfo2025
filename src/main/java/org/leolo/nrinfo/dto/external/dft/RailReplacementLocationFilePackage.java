package org.leolo.nrinfo.dto.external.dft;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RailReplacementLocationFilePackage {

    @JsonProperty("RailReplacementLocation")
    private RailReplacementLocation location;
}
