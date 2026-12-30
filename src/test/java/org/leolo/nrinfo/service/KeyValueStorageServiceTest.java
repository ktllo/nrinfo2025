package org.leolo.nrinfo.service;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.leolo.nrinfo.dao.PersistenceDataDao;
import org.leolo.nrinfo.util.CommonUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
//@Execution(ExecutionMode.SAME_THREAD)
@Import(UnitTestConfig.class)
public class KeyValueStorageServiceTest {

    @Autowired
    private KeyValueStorageService keyValueStorageService;

    @Test
    public void testNotExist() throws SQLException {
        assertFalse(false);
    }

    @Test
    public void testSavingString() throws SQLException {
        final String KEY = "testkey-string-001";
        final String VALUE1 = "lorem ipsum dolor sit amet";
        final String VALUE2 = "consectetur adipiscing elit";
        keyValueStorageService.saveString(KEY, VALUE1);
        assertEquals(VALUE1, keyValueStorageService.getString(KEY));
        keyValueStorageService.saveString(KEY, VALUE2);
        assertEquals(VALUE2, keyValueStorageService.getString(KEY));
    }

    @Test void testSaveLong() {
        final String KEY = "testkey-long-001";
        final long VALUE1 = 1234567890123L;
        final long VALUE2 = 12345678901234L;
        keyValueStorageService.saveLong(KEY, VALUE1);
        assertEquals(VALUE1, keyValueStorageService.getLong(KEY));
        keyValueStorageService.saveLong(KEY, VALUE2);
        assertEquals(VALUE2, keyValueStorageService.getLong(KEY));
    }

    @Test void testSaveDouble() {
        final String KEY = "testkey-double-001";
        final double VALUE = 1234567890.123d;
        final double VALUE2 = 1234567890.1234d;
        keyValueStorageService.saveDouble(KEY, VALUE);
        assertEquals(VALUE, keyValueStorageService.getDouble(KEY));
        keyValueStorageService.saveDouble(KEY, VALUE2);
        assertEquals(VALUE2, keyValueStorageService.getDouble(KEY));
    }

    @Test void testSaveFloat() {
        final String KEY = "testkey-float-001";
        final float VALUE = 1234567890.123f;
        final float VALUE2 = 1234567890.1234f;
        keyValueStorageService.saveFloat(KEY, VALUE);
        assertEquals(VALUE, keyValueStorageService.getFloat(KEY));
        keyValueStorageService.saveFloat(KEY, VALUE2);
        assertEquals(VALUE2, keyValueStorageService.getFloat(KEY));
    }

    @Test void testSaveObject() {
        final String KEY = "testkey-object-001";
        final Instant VALUE = Instant.now();
        final Duration VALUE2 = Duration.ofMillis(1234567890);
        keyValueStorageService.saveObject(KEY, VALUE);
        Instant instant = keyValueStorageService.getObject(KEY);
        assertEquals(VALUE, instant);
        assertThrows(ClassCastException.class, () -> {
            Duration duration = keyValueStorageService.getObject(KEY);
        });
        keyValueStorageService.saveObject(KEY, VALUE2);
        Duration duration2 = keyValueStorageService.getObject(KEY);
        assertEquals(VALUE2, duration2);
        assertThrows(ClassCastException.class, () -> {
            Instant instant2 = keyValueStorageService.getObject(KEY);
        });
    }

    @Test void testSaveUUID() {
        final String KEY = "testkey-uuid-001";
        UUID uuid = UUID.randomUUID();
        UUID uuid2 = CommonUtil.generateUUID();
        keyValueStorageService.saveUUID(KEY, uuid);
        assertEquals(uuid, keyValueStorageService.getUUID(KEY));
        keyValueStorageService.saveUUID(KEY, uuid2);
        assertEquals(uuid2, keyValueStorageService.getUUID(KEY));
    }

    @Test void testSaveBoolean() {
        final String KEY = "testkey-boolean-001";
        keyValueStorageService.saveBoolean(KEY, Boolean.TRUE);
        assertTrue(keyValueStorageService.getBoolean(KEY));
        keyValueStorageService.saveBoolean(KEY, Boolean.FALSE);
        assertFalse(keyValueStorageService.getBoolean(KEY));
    }

    @Test void testSaveInstant() {
        final String KEY = "testkey-instant-001";
        Instant instant = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant instant2 = instant.plus(Duration.ofSeconds(123456789));
        keyValueStorageService.saveInstant(KEY, instant);
        assertEquals(instant, keyValueStorageService.getInstant(KEY));
        keyValueStorageService.saveInstant(KEY, instant2);
        assertEquals(instant2, keyValueStorageService.getInstant(KEY));
    }

    static final Logger logger = LoggerFactory.getLogger(KeyValueStorageServiceTest.class);

    @AfterAll
    static void tearDown() throws SQLException {
        logger.info("Current keys={}", MockedPersistenceDataDao.map.keySet());
    }

}

class MockedPersistenceDataDao implements PersistenceDataDao {

    static Map<String, byte[]> map = new HashMap<>();

    @Override
    public void upsertData(String key, byte[] value) throws SQLException {
        map.put(key, value == null?null:value.clone());
    }

    @Override
    public byte[] getData(String key) throws SQLException {
        byte[] value = map.get(key);
        return value == null ? null : value.clone();
    }

    @Override
    public boolean isKeyExists(String key) throws SQLException {
        return map.containsKey(key);
    }
}
