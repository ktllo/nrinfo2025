package org.leolo.nrinfo.dao;

import org.leolo.nrinfo.model.ReplacementBusStop;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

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

    public List<ReplacementBusStop> getReplacementBusStopByCrsCode(String crs) throws SQLException {
        List<ReplacementBusStop> stops = new ArrayList<ReplacementBusStop>();
        try (
                Connection conn = dataSource.getConnection();
                PreparedStatement ps = conn.prepareStatement(
                        """
                            SELECT
                                *
                            FROM
                                replacement_bus_stop
                            WHERE
                                crs_code = ?
                            """
                )
        ) {
            ps.setString(1, crs);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    stops.add(parseReplacementBusStop(rs));
                }
            }
        }
        return stops;
    }

    private ReplacementBusStop parseReplacementBusStop(ResultSet rs) throws SQLException {
        ReplacementBusStop stop = new ReplacementBusStop();
        stop.setAtcoCode(rs.getString("atoc_code"));
        stop.setCommonName(rs.getString("commonName"));
        stop.setDescription(rs.getString("description"));
        stop.setStreet(rs.getString("street"));
        stop.setNptgRef(rs.getString("nptgReference"));
        stop.setGridType(rs.getString("grid_type"));
        stop.setEasting(rs.getInt("easting"));
        stop.setNorthing(rs.getInt("northing"));
        stop.setLongitude(rs.getDouble("longitude"));
        stop.setLatitude(rs.getDouble("latitude"));
        stop.setStopType(rs.getString("stop_type"));
        stop.setCrsRef(rs.getString("crs_code"));
        stop.setSfoCode(rs.getString("sfo_code"));
        stop.setMarkedStopAtocCode(rs.getString("marked_stop_atoc_code"));
        return stop;
    }

}
