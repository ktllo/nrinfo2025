package org.leolo.nrinfo.dao;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

@Repository
public class ReplacementBusStopDao extends BaseDao {

    private static Logger log = LoggerFactory.getLogger(ReplacementBusStopDao.class);

    @Autowired
    private DataSource dataSource;

    public void upsertDto(org.leolo.nrinfo.dto.external.dft.RailReplacementStopPoint stop) throws Exception {
        try (
                Connection conn = dataSource.getConnection();
                PreparedStatement psChk = conn.prepareStatement(
                        """
                            SELECT
                                1
                            FROM
                                replacement_bus_stop
                            WHERE
                                atoc_code = ?
                            """
                );
                PreparedStatement psIns = conn.prepareStatement(
                        """
                            insert into replacement_bus_stop (
                                                              commonName, description, street, nptgReference, grid_type, 
                                                              easting, northing, longitude, latitude, stop_type, 
                                                              crs_code, sfo_code, marked_stop_atoc_code, revision, created_date, 
                                                              updated_date, atoc_code
                                                              )
                            values (
                                    ?,?,?,?,?,
                                    ?,?,?,?,?,
                                    ?,?,?,?,?,
                                    ?,?
                            );
                            """
                );
                PreparedStatement psUpd = conn.prepareStatement(
                        """
                            UPDATE replacement_bus_stop
                            SET
                                commonName=?, description=?, street=?, nptgReference=?, grid_type=?,
                                easting=?, northing=?, longitude=?, latitude=?, stop_type=?,
                                crs_code=?, sfo_code=?, marked_stop_atoc_code=?, revision=?, created_date=?,
                                updated_date=?
                            WHERE
                                atoc_code=?
                            """
                )
        ) {
            psChk.setString(1, stop.getAtcoCode());
            try (ResultSet rs = psChk.executeQuery()) {
                PreparedStatement ps;
                if (rs.next()) {
                    ps = psUpd;
                } else {
                    ps = psIns;
                }
                ps.setString(1, stop.getCommonName());
                ps.setString(2, stop.getDescription());
                ps.setString(3, stop.getStreet());
                ps.setString(4, stop.getNptgRef());
                ps.setString(5, stop.getGridType());
                ps.setInt(6, stop.getEasting());
                ps.setInt(7, stop.getNorthing());
                ps.setDouble(8, stop.getLongitude());
                ps.setDouble(9, stop.getLatitude());
                ps.setString(10, stop.getStopType());
                ps.setString(11, stop.getCrsRef());
                ps.setString(12, stop.getSfoCode());
                ps.setString(13, stop.getMarkedStopAtocCode());
                ps.setInt(14, stop.getRevisionNumber());
                setTimestamp(ps, 15, stop.getCreationDateTime());
                setTimestamp(ps, 16, stop.getModificationDateTime());
                ps.setString(17, stop.getAtcoCode());
                ps.executeUpdate();
            }
        }
    }

}
