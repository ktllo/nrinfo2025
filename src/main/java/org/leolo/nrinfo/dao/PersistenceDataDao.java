package org.leolo.nrinfo.dao;

import java.sql.SQLException;

public interface PersistenceDataDao {
    void upsertData(String key, byte[] value) throws SQLException;

    byte[] getData(String key) throws SQLException;

    boolean isKeyExists(String key) throws SQLException;
}
