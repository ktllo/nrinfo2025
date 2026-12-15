package org.leolo.nrinfo.dto.response.schedule;

import lombok.Getter;
import lombok.Setter;
import org.leolo.nrinfo.dto.response.TrainScheduleSummary;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class ScheduleDiff {


    private TrainScheduleSummary baseSummary;
    private TrainScheduleSummary overlaySummary;

    private List<ScheduleDiffEntry> locations = new ArrayList<>();
}
