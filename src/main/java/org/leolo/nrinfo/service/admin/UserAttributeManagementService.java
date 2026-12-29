package org.leolo.nrinfo.service.admin;

import org.leolo.nrinfo.dao.UserAttributeDao;
import org.leolo.nrinfo.model.UserAttribute;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.Map;

@Service
public class UserAttributeManagementService {

    private final UserAttributeDao userAttributeDao;
    private Logger logger = LoggerFactory.getLogger(UserAttributeManagementService.class);

    public UserAttributeManagementService(UserAttributeDao userAttributeDao) {
        this.userAttributeDao = userAttributeDao;
    }

    public Map<String, UserAttribute> getUserAttributes() {
        try {
            return userAttributeDao.getAllUserAttributeWithDefaultValue();
        } catch (SQLException e) {
            logger.error(e.getMessage());
            throw new RuntimeException(e);
        }
    }

}
