package org.leolo.nrinfo.dto.external.dft;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
public class RailReplacementLocation {

    @JsonProperty("CreationDateTime") private LocalDateTime  creationDateTime;
    @JsonProperty("FileName") private String fileName;
    @JsonProperty("Modification") private String modificationType;
    @JsonProperty("ModificationDateTime") private LocalDateTime modificationDateTime;
    @JsonProperty("RevisionNumber") private int revisionNumber;
    @JsonProperty("Version") private String version;

    @JsonProperty("StopPoints") private List<RailReplacementStopPoint> stopPoints;

}
