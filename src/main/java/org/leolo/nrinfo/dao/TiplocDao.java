package org.leolo.nrinfo.dao;

import org.leolo.nrinfo.dto.response.StationSearchResult;
import org.leolo.nrinfo.model.Tiploc;
import org.leolo.nrinfo.util.CommonUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

@Repository
public class TiplocDao extends BaseDao{

    @Autowired private DataSource ds;

    private Logger log = LoggerFactory.getLogger(TiplocDao.class);

    public Tiploc getTiplocByTiplocCode (String tiplocCode) throws SQLException {
        try (
                Connection connection = ds.getConnection();
                PreparedStatement ps = connection.prepareStatement("select * from tiploc where tiploc_code = ?")
        ) {
            ps.setString(1, tiplocCode);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return parseResultSet(rs);
                }
            }
        }
        return null;
    }

    public DatabaseOperationResult upsertTiplocs(Collection<Tiploc> tiplocs) throws SQLException {
        DatabaseOperationResult result = new DatabaseOperationResult();
        HashSet<String> pendingItems = new HashSet<String>();
        try (
                Connection connection = ds.getConnection();
                PreparedStatement psIns = connection.prepareStatement(
                        "INSERT INTO tiploc " +
                                "(nalco, stanox, crs_code, description, tps_description, tiploc_code) " +
                                "VALUES (?, ?, ?, ?, ?, ?)"
                );
                PreparedStatement psUpdate = connection.prepareStatement(
                        "UPDATE tiploc " +
                                "SET nalco=?, stanox=?, crs_code=?, description=?, tps_description=? " +
                                "WHERE tiploc_code=?"
                )
        ) {
            connection.setAutoCommit(false);
            for (Tiploc tiploc : tiplocs) {
                Tiploc current = getTiplocByTiplocCode(tiploc.getTiplocCode());
                PreparedStatement ps = null;
                if (current == null) {
                    // To insert
                    if (pendingItems.contains(tiploc.getTiplocCode())) {
                        log.warn("TIPLOC code {} already exists", tiploc.getTiplocCode());
                        continue;
                    }
                    pendingItems.add(tiploc.getTiplocCode());
                    ps = psIns;
                    result.addInserted();
                } else if (!current.equals(tiploc)) {
                    // To Update
                    ps = psUpdate;
                    result.addUpdated();
                } else {
                    // The data is not changed
                    continue;
                }
                ps.setString(1, tiploc.getNalco());
                ps.setString(2, tiploc.getStanox());
                ps.setString(3, tiploc.getCrsCode());
                ps.setString(4, tiploc.getShortDescription());
                ps.setString(5, tiploc.getDescription());
                ps.setString(6, tiploc.getTiplocCode());
                ps.addBatch();
            }
            psIns.executeBatch();
            psUpdate.executeBatch();
            connection.commit();
        }
        return result;
    }

    public DatabaseOperationResult updateTiplocs(Collection<Tiploc> tiplocs) throws SQLException {
        DatabaseOperationResult result = new DatabaseOperationResult();
        HashSet<String> pendingItems = new HashSet<String>();
        try (
                Connection connection = ds.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        "UPDATE tiploc " +
                                "SET nalco=?, stanox=?, crs_code=?, description=?, tps_description=? " +
                                "WHERE tiploc_code=?"
                )
        ) {
            connection.setAutoCommit(false);
            for (Tiploc tiploc : tiplocs) {
                Tiploc current = getTiplocByTiplocCode(tiploc.getTiplocCode());
                if (current.equals(tiploc)) {
                     continue;
                }
                result.addUpdated();
                ps.setString(1, tiploc.getNalco());
                ps.setString(2, tiploc.getStanox());
                ps.setString(3, tiploc.getCrsCode());
                ps.setString(4, tiploc.getShortDescription());
                ps.setString(5, tiploc.getDescription());
                ps.setString(6, tiploc.getTiplocCode());
                ps.addBatch();
            }
            ps.executeBatch();
            connection.commit();
        }
        return result;
    }

    public DatabaseOperationResult deleteTiplocs(Collection<Tiploc> tiplocs) throws SQLException {
        DatabaseOperationResult result = new DatabaseOperationResult();
        try (
                Connection connection = ds.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        "DELETE FROM tiploc WHERE tiploc_code = ?"
                )
        ) {
            connection.setAutoCommit(false);
            for (Tiploc tiploc : tiplocs) {
                ps.setString(1, tiploc.getTiplocCode());
                ps.addBatch();
                result.addDeleted();
            }
            ps.executeBatch();
            connection.commit();
        }
        return result;
    }

    private Tiploc parseResultSet(ResultSet rs) throws SQLException {
        Tiploc tiploc = new Tiploc();
        tiploc.setTiplocCode(rs.getString("tiploc_code"));
        tiploc.setNalco(rs.getString("nalco"));
        tiploc.setStanox(rs.getString("stanox"));
        tiploc.setCrsCode(rs.getString("crs_code"));
        tiploc.setShortDescription(rs.getString("description"));
        tiploc.setDescription(rs.getString("tps_description"));
        return tiploc;
    }

    public List<Tiploc> doDetailedSearch(String query, int maxSize, int offSet) throws SQLException {
        query = query.toUpperCase();
        String processedQuery = "%"+query+"%";
        List<Tiploc> tiplocs = new ArrayList<>(maxSize);
        try (
                Connection connection = ds.getConnection();
                PreparedStatement ps = connection.prepareStatement("""
                                ( 
                                  SELECT tiploc_code, nalco, stanox, crs_code, description, tps_description, 0 AS rank 
                                  FROM tiploc 
                                  WHERE crs_code = ? 
                                )
                                UNION ALL 
                                ( 
                                  SELECT tiploc_code, nalco, stanox, crs_code, description, tps_description, 1 AS rank
                                  FROM tiploc
                                  WHERE 
                                        tps_description = ?
                                    AND (crs_code <> ? or crs_code is null)
                                )
                                UNION ALL
                                (
                                  SELECT tiploc_code, nalco, stanox, crs_code, description, tps_description, 2 AS rank
                                  FROM tiploc
                                  WHERE 
                                        tps_description LIKE ?
                                    AND (crs_code <> ? or crs_code is null)
                                ) 
                                UNION ALL
                                (
                                  SELECT tiploc_code, nalco, stanox, crs_code, description, tps_description, 3 AS rank
                                  FROM tiploc
                                  WHERE 
                                        nalco = ?
                                ) 
                                UNION ALL
                                (
                                  SELECT tiploc_code, nalco, stanox, crs_code, description, tps_description, 4 AS rank
                                  FROM tiploc
                                  WHERE 
                                        stanox = ?
                                ) 
                                ORDER BY rank, tps_description
                                LIMIT ?,?
                                """)
        ) {
            setString(ps, 1, query);
            setString(ps, 2, query);
            setString(ps, 3, query);
            setString(ps, 4, processedQuery);
            setString(ps, 5, query);
            setString(ps, 6, query);
            setString(ps, 7, query);
            ps.setInt(8, offSet);
            ps.setInt(9, maxSize);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    tiplocs.add(parseResultSet(rs));
                }
            }
        }
        return tiplocs;
    }


    public List<StationSearchResult> doSimpleSearch(String query, int maxSize, int offSet) throws SQLException {
        return doSimpleSearch(query, maxSize, offSet, false);
    }

    private static final String SQL_SIMPLE_SEARCH_CRS_ONLY =
                                """
                                (
                                  SELECT tiploc_code, crs_code, tps_description, 0 AS `rank`
                                  FROM tiploc
                                  WHERE crs_code = ?
                                )
                                UNION ALL
                                (
                                  SELECT tiploc_code, crs_code, tps_description, 1 AS `rank`
                                  FROM tiploc
                                  WHERE crs_code IS NOT NULL
                                    AND tps_description = ?
                                    AND crs_code <> ?
                                )
                                UNION ALL
                                (
                                  SELECT tiploc_code, crs_code, tps_description, 2 AS `rank`
                                  FROM tiploc
                                  WHERE crs_code IS NOT NULL
                                    AND tps_description LIKE ?
                                    AND crs_code <> ?
                                )
                                ORDER BY `rank`, tps_description
                                LIMIT ?,?
                                """;

    private static final String SQL_SIMPLE_SEARCH_ALL =
                                """
                                (
                                  SELECT tiploc_code, crs_code, tps_description, 0 AS `rank`
                                  FROM tiploc
                                  WHERE crs_code = ?
                                )
                                UNION ALL
                                (
                                  SELECT tiploc_code, crs_code, tps_description, 1 AS `rank`
                                  FROM tiploc
                                  WHERE crs_code IS NOT NULL
                                    AND tps_description = ?
                                    AND crs_code <> ?
                                )
                                UNION ALL
                                (
                                  SELECT tiploc_code, crs_code, tps_description, 2 AS `rank`
                                  FROM tiploc
                                  WHERE crs_code IS NOT NULL
                                    AND tps_description LIKE ?
                                    AND crs_code <> ?
                                )
                                UNION ALL
                                ( 
                                  SELECT tiploc_code, crs_code, tps_description, 3 AS `rank`
                                  FROM tiploc
                                  WHERE
                                        tps_description = ?
                                    AND crs_code IS NULL
                                )
                                UNION ALL
                                (
                                  SELECT tiploc_code, crs_code, tps_description, 4 AS `rank`
                                  FROM tiploc
                                  WHERE
                                        tps_description LIKE ?
                                    AND crs_code IS NULL
                                ) 
                                ORDER BY `rank`, tps_description
                                LIMIT ?,?
                                """;

    public List<StationSearchResult> doSimpleSearch(String query, int maxSize, int offSet, boolean showAll) throws SQLException {
        query = query.toUpperCase();
        String processedQuery = query+"%";
        List<StationSearchResult> results = new ArrayList<StationSearchResult>();
        String sql = showAll?SQL_SIMPLE_SEARCH_ALL:SQL_SIMPLE_SEARCH_CRS_ONLY;
        try (
                Connection connection = ds.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                    sql
                )
        ) {
            int pos = 0;
            ps.setString(++pos, query);
            ps.setString(++pos, query);
            ps.setString(++pos, query);
            ps.setString(++pos, processedQuery);
            ps.setString(++pos, query);
            if (showAll) {
                ps.setString(++pos, query);
                ps.setString(++pos, processedQuery);
            }
            ps.setInt(++pos, offSet);
            ps.setInt(++pos, maxSize);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    results.add(new StationSearchResult(
                            rs.getString(3),
                            rs.getString(1),
                            rs.getString(2)
                    ));
                }
            }
        }
        return results;
    }

    public List<String> findAssociatedTiplocs(String tiploc) throws SQLException {
        ArrayList<String> tiplocs = new ArrayList<>();
        try (
                Connection connection = ds.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        "SELECT group_member from v_auto_tiploc_group " +
                                "where given_code = ? and group_member <> ? " +
                                "order by group_member"
                )
        ) {
            ps.setString(1, tiploc);
            ps.setString(2, tiploc);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    tiplocs.add(rs.getString(1));
                }
            }
        }
        return tiplocs;
    }

    public List<String> getGroupCrsCodes(String tiplocCode) throws SQLException {
        List<String> groupCrsCodes = new ArrayList<>();
        try (
                Connection connection = ds.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        """
                            SELECT DISTINCT
                                t.crs_code
                            FROM tiploc t
                            WHERE
                                t.tiploc_code in (
                                    SELECT v.group_member from v_auto_tiploc_group v
                                    where v.given_code = ?
                                    order by v.group_member
                                )
                                and t.crs_code is not null
                            """
                )
        ) {
            ps.setString(1, tiplocCode);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    groupCrsCodes.add(rs.getString(1));
                }
            }
        }
        return groupCrsCodes;
    }

    public String getManualMappedCrsCode(String tiplocCode) throws SQLException {
        try (
                Connection connection = ds.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        """
                            SELECT mscm.crs_code
                            FROM
                                v_auto_tiploc_group vatg
                                JOIN manual_station_crs_map mscm ON vatg.group_member = mscm.tiploc_code
                            WHERE
                                vatg.given_code = ?
                            """
                )
        ) {
            ps.setString(1, tiplocCode);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getString(1);
                }
            }
        }
        return null;
    }

    public String getPreferredManualGroupCrsCode(String tiplocCode) throws SQLException {
        try (
                Connection connection = ds.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        """
                            SELECT
                                t.crs_code
                            FROM
                                tiploc_group tg
                                JOIN tiploc t ON tg.tiploc_code = t.tiploc_code
                            WHERE
                                tg.tiploc_group_id IN (
                                    SELECT
                                        tgs.tiploc_group_id
                                    FROM
                                        tiploc_group tgs
                                    WHERE
                                        tgs.tiploc_code = ?
                                )
                            LIMIT 1
                            """
                )
        ) {
            ps.setString(1, tiplocCode);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getString(1);
                }
            }
        }
        return null;
    }

    public List<String> findTiplocCodeByNalco(String nalco) throws SQLException {
        ArrayList<String> tiplocs = new ArrayList<>();
        try (
                Connection connection = ds.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        "SELECT tiploc.tiploc_code FROM tiploc WHERE nalco = ?"
                )
        ) {
            ps.setString(1, nalco);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    tiplocs.add(rs.getString(1));
                }
            }
        }
        return tiplocs;
    }

    public List<String> findTiplocCodeByStanox(String stanox) throws SQLException {
        ArrayList<String> tiplocs = new ArrayList<>();
        try (
                Connection connection = ds.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        "SELECT tiploc.tiploc_code FROM tiploc WHERE stanox = ?"
                )
        ) {
            ps.setString(1, stanox);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    tiplocs.add(rs.getString(1));
                }
            }
        }
        return tiplocs;
    }    public List<String> findTiplocCodeByCrsCode(String crsCode) throws SQLException {
        ArrayList<String> tiplocs = new ArrayList<>();
        try (
                Connection connection = ds.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        "SELECT tiploc.tiploc_code FROM tiploc WHERE crs_code = ?"
                )
        ) {
            ps.setString(1, crsCode);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    tiplocs.add(rs.getString(1));
                }
            }
        }
        return tiplocs;
    }

    public List<String> getManualGroupMembers(String tiploc) throws SQLException {
        ArrayList<String> groupMembers = new ArrayList<>();
        try (
                Connection connection = ds.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        """
                            SELECT
                                tg2.tiploc_code
                            FROM
                                tiploc_group tg1
                                JOIN tiploc_group tg2 ON tg1.tiploc_group_id=tg2.tiploc_group_id
                            WHERE
                                    tg1.tiploc_code <> tg2.tiploc_code
                                and tg1.tiploc_code = ?
                            """
                )
        ) {
            ps.setString(1, tiploc);
            log.debug("Looking for manual group members: TIPLOC:{}", tiploc);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    groupMembers.add(rs.getString(1));
                }
            }
        }
        return groupMembers;
    }

    public List<String> getDisplayNameByTiplocCode(String tiplocCode) throws SQLException {
        try (Connection connection = ds.getConnection()) {
            //Check is there one set manually
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT display_name from manual_station_display_name where tiploc_code = ?"
            )) {
                ps.setString(1, tiplocCode);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return List.of(rs.getString(1));
                    }
                }
            }
            //Check is there one set manually in same auto group
            try (PreparedStatement ps = connection.prepareStatement(
                    """
                        SELECT
                            display_name 
                        from 
                            v_auto_tiploc_group vatg 
                            join manual_station_display_name msdn on vatg.group_member = msdn.tiploc_code
                        where
                            vatg.given_code = ?
                        order by 
                            length(display_name)
                        """
            )) {
                ps.setString(1, tiplocCode);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return List.of(rs.getString(1));
                    }
                }
            }
            //Find the one in the group with shortest name
            try (PreparedStatement ps = connection.prepareStatement(
                    """
                        SELECT
                            tps_description
                        FROM
                            v_auto_tiploc_group vatg 
                            join tiploc t on vatg.group_member = t.tiploc_code
                        where
                            vatg.given_code = ?
                        order by
                            length(tps_description)
                        """
            )) {
                ps.setString(1, tiplocCode);
                try (ResultSet rs = ps.executeQuery()) {
                    List<String> displayNames = new ArrayList<>();
                    while (rs.next()) {
                        displayNames.add(CommonUtil.toCamelCase(rs.getString(1)));
                    }
                    return displayNames;
                }
            }
        }
    }

    public List<Tiploc> getTiplocsByOffsets(int offset, int limit) throws SQLException {
        log.debug("Getting tiplocs from offset {} limit {}", offset, limit);
        List<Tiploc> tiplocs = new ArrayList<>();
        try (
                Connection connection = ds.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        """
                            SELECT
                                *
                            FROM
                                tiploc
                            LIMIT ?,?
                            """
                )
        ) {
            ps.setInt(1, offset);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    tiplocs.add(parseResultSet(rs));
                }
            }
        }
        return tiplocs;
    }

}
