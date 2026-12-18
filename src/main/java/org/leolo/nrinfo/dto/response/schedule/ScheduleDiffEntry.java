package org.leolo.nrinfo.dto.response.schedule;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import lombok.Setter;

import java.util.Objects;

@Getter
@Setter
public class ScheduleDiffEntry {

    public boolean isDifferent() {
        if (baseDetail == null || otherDetail == null) {
            return true;
        }
        return !baseDetail.equals(otherDetail);
    }

    private String tiplocCode;
    private String locationName;
    private String displayName;
    private String crsCode;

    @JsonInclude(JsonInclude.Include.ALWAYS)
    private EntryDetail baseDetail;
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private EntryDetail otherDetail;


    @Getter
    @Setter
    public static class EntryDetail {
        //WTT
        private String wttArrivalTime;
        private String wttDepartureTime;
        private String wttPassTime;

        //GBTT
        private String gbttArrivalTime;
        private String gbttDepartureTime;

        //Line and Path
        private String line;
        private String path;
        private String platform;

        //Allowance
        private String pathingAllowance;
        private String performanceAllowance;
        private String engineeringAllowance;

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof EntryDetail that)) return false;
            return Objects.equals(wttArrivalTime, that.wttArrivalTime) && Objects.equals(wttDepartureTime, that.wttDepartureTime) && Objects.equals(wttPassTime, that.wttPassTime) && Objects.equals(gbttArrivalTime, that.gbttArrivalTime) && Objects.equals(gbttDepartureTime, that.gbttDepartureTime) && Objects.equals(line, that.line) && Objects.equals(path, that.path) && Objects.equals(platform, that.platform) && Objects.equals(pathingAllowance, that.pathingAllowance) && Objects.equals(performanceAllowance, that.performanceAllowance) && Objects.equals(engineeringAllowance, that.engineeringAllowance);
        }

        @Override
        public int hashCode() {
            return Objects.hash(wttArrivalTime, wttDepartureTime, wttPassTime, gbttArrivalTime, gbttDepartureTime, line, path, platform, pathingAllowance, performanceAllowance, engineeringAllowance);
        }

        @JsonIgnore
        public boolean isPass() {
            return wttPassTime!=null;
        }
    }

}
