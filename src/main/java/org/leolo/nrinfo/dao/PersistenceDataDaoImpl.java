package org.leolo.nrinfo.dao;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

@Repository
public class PersistenceDataDaoImpl extends BaseDao implements PersistenceDataDao {


    @Autowired
    private DataSource dataSource;

    private static Logger logger = LoggerFactory.getLogger(PersistenceDataDaoImpl.class);

    @Override
    public void upsertData(String key, byte[] value) throws SQLException {
        try (
                Connection connection = dataSource.getConnection();
                PreparedStatement psChk = connection.prepareStatement(
                        """
                            SELECT 1
                            FROM
                                persistence_data
                            WHERE
                                field_name = ?
                            """
                );
                PreparedStatement psIns = connection.prepareStatement(
                        """
                            INSERT INTO
                                persistence_data(data, field_name)
                            VALUES (?, ?)
                            """
                );
                PreparedStatement psUpd = connection.prepareStatement(
                        """
                            UPDATE
                                persistence_data
                            SET
                                data = ?
                            WHERE
                                field_name = ?
                            """
                )
        ) {
            psChk.setString(1, key);
            try (
                    ResultSet rsChk = psChk.executeQuery()
            ) {
                PreparedStatement psActual;
                if (rsChk.next()) {
                    //Do Update
                    logger.debug("Updating field {}, data length {}", key, value.length);
                    psActual = psUpd;
                } else {
                    //Do Insert
                    logger.debug("Inserting field {}, data length {}", key, value.length);
                    psActual = psIns;
                }
                psActual.setBytes(1, value);
                psActual.setString(2, key);
                int rowsAffected = psActual.executeUpdate();
                logger.debug("Rows affected: {}", rowsAffected);
            }
        }
    }

    @Override
    public byte[] getData(String key) throws SQLException {
        try (
                Connection connection = dataSource.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        """
                            SELECT
                                data
                            FROM
                                persistence_data
                            WHERE
                                field_name = ?
                            """
                )
        ) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getBytes(1);
                }
            }
        }
        return null;
    }

    @Override
    public boolean isKeyExists(String key) throws SQLException {
        try (
                Connection connection = dataSource.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        """
                            SELECT
                                1
                            FROM
                                persistence_data
                            WHERE
                                field_name = ?
                            """
                )
        ) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

}
