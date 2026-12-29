package org.leolo.nrinfo.service;

import lombok.Getter;
import lombok.Setter;
import org.leolo.nrinfo.Constants;
import org.leolo.nrinfo.dao.UserDao;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Scope;
import org.springframework.context.annotation.ScopedProxyMode;
import org.springframework.stereotype.Service;
import org.springframework.web.context.WebApplicationContext;

import javax.naming.OperationNotSupportedException;
import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Set;
import java.util.TreeSet;

@Service
@Scope(scopeName = WebApplicationContext.SCOPE_REQUEST, proxyMode = ScopedProxyMode.TARGET_CLASS)
public class UserPermissionService {

    private TreeSet<String> permissionCache = new TreeSet<>();
    private long cacheTime = Long.MIN_VALUE;
    @Getter
    private boolean hasData = false;
    @Autowired private ConfigurationService configurationService;
    @Autowired private UserDao userDao;
    @Autowired private CurrentUserService currentUserService;
    private final Object SYNC_TOKEN = new Object();
    private Logger logger = LoggerFactory.getLogger(UserPermissionService.class);
    @Autowired
    private UserService userService;

    private void checkCacheAge() {
        long maxAge = Long.parseLong(configurationService.getConfiguration("auth.permission_cache","120"))*1000;
        if (System.currentTimeMillis() - cacheTime > maxAge) {
            hasData = false;
            synchronized (SYNC_TOKEN) {
                permissionCache.clear();
            }
        }
    }

    private void loadCache() {
        synchronized (SYNC_TOKEN) {
            cacheTime = System.currentTimeMillis();
            try {
                permissionCache.addAll(userDao.getPermissionForUser(currentUserService.getUserId()));
                hasData = true;
            } catch (SQLException e) {
                hasData = false;
                logger.error("Error loading user permission - {}", e.getMessage(), e);
            }
        }
    }

    public boolean hasPermission(String permission) {
        loadCache();
        synchronized (SYNC_TOKEN) {
            return permissionCache.contains(permission);
        }
    }

    public Set<String> getPermissionList() {
        loadCache();
        TreeSet<String> permissions = new TreeSet<>();
        synchronized (SYNC_TOKEN) {
            permissions.addAll(permissionCache);
        }
        return permissions;
    }

    public void rebuildCache() {
        hasData = false;
        synchronized (SYNC_TOKEN) {
            permissionCache.clear();
        }
    }


    /**
     * Get the user ID of the current user. <code>0</code> if the user is not authenticated
     *
     * @see CurrentUserService#getUserId()
     */
    @Deprecated
    public int getUserId() {
        return currentUserService.getUserId();
    }

    public boolean isAdmin() {
        final int ADMIN_GROUP_ID = userService.getGroupIdByGroupName(configurationService.getString(Constants.Configuration.ADMIN_GROUP_NAME));
        if (ADMIN_GROUP_ID == -1) {
            return false;
        }
        try {
            return userDao.isUserMemberofGroup(currentUserService.getUserId(), ADMIN_GROUP_ID);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }


}
