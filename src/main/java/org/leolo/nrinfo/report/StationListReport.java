package org.leolo.nrinfo.report;


import org.leolo.nrinfo.dao.NaptanDao;
import org.leolo.nrinfo.dao.TiplocDao;
import org.leolo.nrinfo.model.Naptan;
import org.leolo.nrinfo.model.Tiploc;
import org.leolo.nrinfo.model.report.ExecutionResult;
import org.leolo.nrinfo.model.report.ReportParameters;
import org.leolo.nrinfo.service.TiplocService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.sql.SQLException;
import java.util.List;

@Component
public class StationListReport extends ReportProvider {

    public static final int BATCH_SIZE = 500;
    private final TiplocDao tiplocDao;

    private static final Logger logger = LoggerFactory.getLogger(StationListReport.class);
    private final TiplocService tiplocService;
    private final NaptanDao naptanDao;

    public StationListReport(TiplocDao tiplocDao, TiplocService tiplocService, NaptanDao naptanDao) {
        super();
        this.tiplocDao = tiplocDao;
        this.tiplocService = tiplocService;
        this.naptanDao = naptanDao;
    }

    /*
     * Columns
     * TIPLOC
     * tps_desc
     * display name
     * crs
     * display crs
     * NALCO
     * STANOX
     * **NEXT PHRASE**
     *
     */
    @Override
    public ExecutionResult executeReport(List<ReportParameters> parametersList) {
        ExecutionResult er = new ExecutionResult();
        er.setHeader(List.of(
                "TIPLOC Code",
                "Description",
                "Display Name",
                "CRS Code",
                "Main CRS Code",
                "Alt CRS used",
                "NALCO",
                "STANOX",
                "Northing",
                "Easting"
        ));
        int offset = 0;
        while (true) {
            try {
                List<Tiploc> tiplcos = tiplocDao.getTiplocsByOffsets(offset, BATCH_SIZE);
                if (tiplcos.isEmpty()) {
                    break;
                }
                offset += BATCH_SIZE;
                for(Tiploc tiploc : tiplcos) {
                    String description = tiploc.getDescription();
                    String displayName = tiplocService.getDisplayNameByTiplocCode(tiploc.getTiplocCode());
                    String crsCode = tiploc.getCrsCode()==null?"":tiploc.getCrsCode();
                    String displayCrs = tiplocService.getActualCrsCode(tiploc.getTiplocCode());
                    displayCrs = displayCrs==null?"":displayCrs;
                    String nalco = tiploc.getNalco()==null?"":tiploc.getNalco();
                    String stanox = tiploc.getStanox()==null?"":tiploc.getStanox();
                    Naptan naptan = naptanDao.getNaptanByAtocCode("9100"+tiploc.getTiplocCode());
                    String northing = naptan==null?"":""+naptan.getNorthing();
                    String easting = naptan==null?"":""+naptan.getEasting();
                    er.addRow(
                            List.of(
                                    tiploc.getTiplocCode(),
                                    description,
                                    displayName,
                                    crsCode,
                                    displayCrs,
                                    crsCode.equals(displayCrs)?"No":"Yes",
                                    nalco,
                                    stanox,
                                    northing,
                                    easting
                            )
                    );
                }
            } catch (SQLException e) {
                logger.error(e.getMessage());
                throw new RuntimeException(e);
            }
        }
        return er;
    }
}
