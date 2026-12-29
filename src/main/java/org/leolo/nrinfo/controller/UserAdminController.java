package org.leolo.nrinfo.controller;

import org.leolo.nrinfo.Constants;
import org.leolo.nrinfo.model.UserAttribute;
import org.leolo.nrinfo.service.APIAuthenticationService;
import org.leolo.nrinfo.service.AuthenticationTokenService;
import org.leolo.nrinfo.service.ConfigurationService;
import org.leolo.nrinfo.service.UserPermissionService;
import org.leolo.nrinfo.service.admin.UserAttributeManagementService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.TreeMap;

@RestController
@RequestMapping("/api/user")
public class UserAdminController {


    @Autowired private AuthenticationTokenService authenticationTokenService;
    @Autowired private APIAuthenticationService apiAuthenticationService;
    @Autowired private UserPermissionService userPermissionService;
    @Autowired private ConfigurationService configurationService;

    private Logger logger = LoggerFactory.getLogger(UserAdminController.class);
    @Autowired
    private UserAttributeManagementService userAttributeManagementService;

    @RequestMapping(
            value = "attr",
            method = RequestMethod.GET
    )
    public ResponseEntity<?> listUserAttribute() {
        ResponseEntity<?> returnValue = doPreExecuteChecks();
        if (returnValue != null) {
            return returnValue;
        }
        logger.debug("listUserAttribute");
        Map<String, UserAttribute> attributeMap = userAttributeManagementService.getUserAttributes();
        Map<String, org.leolo.nrinfo.dto.response.admin.UserAttribute> resultMap = new TreeMap<>();
        for (String attributeId : attributeMap.keySet()) {
            resultMap.put(attributeId, org.leolo.nrinfo.dto.response.admin.UserAttribute.convertFromModel(
                    attributeMap.get(attributeId)
            ));
        }
        return ResponseEntity.ok(
                Map.of(
                        "result", "success",
                        "attributes", resultMap
                )
        );
    }


    private ResponseEntity<?> doPreExecuteChecks() {
        if (!apiAuthenticationService.isAuthenticated()) {
            return ResponseUtil.buildUnauthorizedResponse();
        }
        if (!userPermissionService.hasPermission(Constants.Permission.GENERIC_ADMIN)) {
            return ResponseUtil.buildForbiddenResponse();
        }
        return null;
    }

}
