package org.leolo.nrinfo.service;

import org.leolo.nrinfo.Constants;
import org.leolo.nrinfo.dao.NaptanDao;
import org.leolo.nrinfo.model.Naptan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.sql.SQLException;

@Service
public class StopPointService {

    @Autowired private NaptanDao naptanDao;

    public Naptan getNaptanByTiplocCode(String tiplocCode) {
        try {
            return naptanDao.getNaptanByAtocCode(Constants.Identifier.NAPTAN_CODE_PREFIX_FOR_TIPLOC_CODE+tiplocCode);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

}
