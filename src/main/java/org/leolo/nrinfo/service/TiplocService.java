package org.leolo.nrinfo.service;

import org.leolo.nrinfo.dao.DatabaseOperationResult;
import org.leolo.nrinfo.dao.TiplocDao;
import org.leolo.nrinfo.model.Tiploc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class TiplocService {

    @Autowired private TiplocDao tiplocDao;

    private Logger logger = LoggerFactory.getLogger(TiplocService.class);

    private TreeMap<String, Tiploc> tiplocCache = new TreeMap<>();
    private TreeMap<String, String> displayNameCache = new TreeMap<>();

    private TreeMap<String, String> crsCache = new TreeMap<>();

    public static final String [] FIXED_CASE_NAME_TOKENS = {
            "GBRf",
            "CE",
            "HL",
            "LL",
            "CTRL",
            "FH",
            "FHH",
            "FLHH",
            "SNCF",
            "SNCB",
            "EWS",
            "LT",
            "MoD",
            "FLHH",
            "DRS",
            "LUL",
            "LRT",
            "LMD",
            "RSMD",
            "GPL",
            "SBB",
            "GB",
            "DB",
            "TMO",
            "HHR",
            "LP",
            "CVL",
            "LHS"
    };

    @Scheduled(fixedRate = 3600_000)
    public void clearCache() {
        logger.info("Clearing cache");
        tiplocCache = new TreeMap<>();
        displayNameCache = new TreeMap<>();
        crsCache = new TreeMap<>();
    }

    public Tiploc getTiplocByTiplocCode(String tiplocCode) {
        Tiploc tiploc = tiplocCache.get(tiplocCode);
        if (tiploc == null) {
            //Fetch from database
            try {
                tiploc = tiplocDao.getTiplocByTiplocCode(tiplocCode);
                tiplocCache.put(tiplocCode, tiploc);
            } catch (SQLException e) {
                throw new RuntimeException(e);
            }
        }
        return tiploc;
    }

    public Collection<String> getGroupMembers(String tiplocCode) throws SQLException {
        return tiplocDao.findAssociatedTiplocs(tiplocCode);
    }

    public Map<String, Tiploc> getTiplocsByTiplocCodes(Collection<String> tiplocs) {
        HashMap<String, Tiploc> tiplocMap = new HashMap<>();
        for (String tiplocCode : tiplocs) {
            Tiploc tiploc = getTiplocByTiplocCode(tiplocCode);
            if (tiploc != null) {
                tiplocMap.put(tiplocCode, tiploc);
            }
        }
        return tiplocMap;
    }

    public DatabaseOperationResult processTiplocBatch(Collection<org.leolo.nrinfo.dto.external.networkrail.Tiploc> tiplocs) {
        DatabaseOperationResult result = new DatabaseOperationResult();
        ArrayList<Tiploc> toInsert = new ArrayList<Tiploc>(tiplocs.size());
        ArrayList<Tiploc> toUpdate = new ArrayList<>(tiplocs.size());
        ArrayList<Tiploc> toDelete = new ArrayList<>(tiplocs.size());
        for (org.leolo.nrinfo.dto.external.networkrail.Tiploc tiploc : tiplocs) {
            if ("Create".equalsIgnoreCase(tiploc.getTransactionType())) {
                toInsert.add(tiploc.toModel());
            } else if ("update".equalsIgnoreCase(tiploc.getTransactionType())) {
                toUpdate.add(tiploc.toModel());
            } else if ("delete".equalsIgnoreCase(tiploc.getTransactionType())) {
                toDelete.add(tiploc.toModel());
            } else {
                logger.warn("Unknown transaction type {} for TIPLOC {}", tiploc.getTransactionType(), tiploc.getTiplocCode());
            }
        }
        //We will be actually performing an upsert for insert because all records are create in a full data load
        try {
            result.add(tiplocDao.upsertTiplocs(toInsert));
            result.add(tiplocDao.updateTiplocs(toUpdate));
            result.add(tiplocDao.deleteTiplocs(toDelete));
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        logger.info("TIPLOC Batch : Batch Size {}, Inserted {}, Updated {}, Deleted {}",
                tiplocs.size(), result.getInserted(), result.getUpdated(), result.getDeleted());
        return result;
    }

    public String getDisplayNameByTiplocCode(String tiplocCode) {
        if (displayNameCache.containsKey(tiplocCode)) {
            return displayNameCache.get(tiplocCode);
        }
        //TODO: Get the display name from database
        try {
            List<String> displayNames = tiplocDao.getDisplayNameByTiplocCode(tiplocCode);
            if (displayNames.size() == 0) {
                return null;
            }
            String displayName = displayNames.get(0);
            int idx = displayName.lastIndexOf(" Signal ");
            if (idx != -1) {
                displayName = displayName.substring(0, idx + 8) + displayName.substring(idx + 8).toUpperCase();
            }
            idx = displayName.lastIndexOf(" Sig. ");
            if (idx != -1) {
                displayName = displayName.substring(0, idx + 6) + displayName.substring(idx + 6).toUpperCase();
            }
            Pattern sigPattern = Pattern.compile("[A-Za-z]+[0-9]+");
            displayName = sigPattern.matcher(displayName).replaceAll(matchResult -> matchResult.group().toUpperCase());
            String [] tokens = displayName.split(" ");
            StringBuilder sb = new StringBuilder();
tokens:     for (String token : tokens) {
                boolean wrapped = token.startsWith("(") && token.endsWith(")");
                if (wrapped) {
                    token = token.substring(1, token.length() - 1);
                }
                for (String fixedCaseToken: FIXED_CASE_NAME_TOKENS) {
                    if (token.equalsIgnoreCase(fixedCaseToken)) {
                        if (wrapped) {
                            sb.append("(").append(fixedCaseToken).append(") ");
                        } else {
                            sb.append(fixedCaseToken).append(" ");
                        }
                        continue tokens;
                    }
                }
                if (wrapped) {
                    sb.append("(").append(token).append(") ");
                } else {
                    sb.append(token).append(" ");
                }
            }
            displayName = sb.toString().strip();
            displayNameCache.put(tiplocCode, displayName);
            return displayName;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public String getActualCrsCode(String tiplocCode) throws SQLException {
        //Try to get it from cache
        if (crsCache.containsKey(tiplocCode)) {
            return crsCache.get(tiplocCode);
        }
        String crs = tiplocDao.getManualMappedCrsCode(tiplocCode);
        if (crs == null) {
            List<String> groupCrss = tiplocDao.getGroupCrsCodes(tiplocCode);
            if (groupCrss.size() == 1) {
                crs = groupCrss.getFirst();
            } else {
                crs = tiplocDao.getPreferredManualGroupCrsCode(tiplocCode);
                if (crs == null && tiplocCache.containsKey(tiplocCode)) {
                    crs = tiplocCache.get(tiplocCode).getCrsCode();
                }
            }
        }
        crsCache.put(tiplocCode, crs);
        return crs;
    }

}
