package org.leolo.nrinfo.dto.request;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ScheduleDiff {

    private String baseUid;
    private String otherUid;

    private String baseDate;
    private String otherDate;

    public boolean validate() {
        return baseUid != null && otherUid != null && baseDate != null && otherDate != null;
    }

}
