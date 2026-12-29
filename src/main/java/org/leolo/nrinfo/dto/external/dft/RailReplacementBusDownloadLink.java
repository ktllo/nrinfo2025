package org.leolo.nrinfo.dto.external.dft;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
public class RailReplacementBusDownloadLink {
    private String downloadUrl;
    private String filename;
    private String format;
    private Instant validFromUtc;
    private Instant validToUtc;
}
