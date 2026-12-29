package org.leolo.nrinfo.service;

import org.leolo.nrinfo.dao.PersistenceDataDao;
import org.leolo.nrinfo.dao.PersistenceDataDaoImpl;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration
public class UnitTestConfig {

    @Bean @Primary
    public PersistenceDataDao persistenceDataDao() {
        return new MockedPersistenceDataDao();
    }

}
