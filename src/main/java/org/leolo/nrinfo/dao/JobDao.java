package org.leolo.nrinfo.dao;

import org.leolo.nrinfo.dto.request.JobSearch;
import org.leolo.nrinfo.dto.response.JobMessage;
import org.leolo.nrinfo.enums.JobMessageType;
import org.leolo.nrinfo.model.Job;
import org.leolo.nrinfo.model.JobRecord;
import org.leolo.nrinfo.util.CommonUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.io.ByteArrayOutputStream;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.TreeSet;
import java.util.UUID;

@Repository
public class JobDao extends BaseDao{

    @Autowired private DataSource datasource;
    private Logger logger = LoggerFactory.getLogger(JobDao.class);

    public void insertJob(Job job) throws Exception {
        try (
                Connection connection = datasource.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        "insert into job " +
                                "(job_id, job_owner, job_class, submitted_time, job_status)" +
                                "values (?, ?, ?, now(), 'Q')"
                )
        ) {
            ps.setBytes(1, CommonUtil.uuidToBytes(job.getJobId()));
            ps.setInt(2, job.getJobOwner());
            ps.setString(3, job.getJobClass());
            ps.executeUpdate();
        }
    }

    public void markJobStart(Job job) throws Exception {
        try (
                Connection connection = datasource.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        "update job set job_status = 'R', started_time = now() where job_id = ?"
                )
        ) {
            ps.setBytes(1, CommonUtil.uuidToBytes(job.getJobId()));
            ps.executeUpdate();
        }
    }
    public void markJobDone(Job job) throws Exception {
        try (
                Connection connection = datasource.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        "update job set job_status = 'D', finished_time = now() where job_id = ?"
                )
        ) {
            ps.setBytes(1, CommonUtil.uuidToBytes(job.getJobId()));
            ps.executeUpdate();
        }
    }

    public void markJobFailed(Job job, Throwable throwable) throws Exception {

        try (
                Connection connection = datasource.getConnection();
                PreparedStatement psJob = connection.prepareStatement(
                        "update job set job_status = 'F', finished_time = now() where job_id = ?"
                );
                PreparedStatement psOut = connection.prepareStatement(
                        "insert into job_output (job_output_id, job_id, output_type, output_data, message_time) " +
                                "values (?, ?, 'E', ?, NOW())"
                )
        ) {
            connection.setAutoCommit(false);
            psOut.setBytes(1, CommonUtil.uuidToBytes(CommonUtil.generateUUID()));
            psOut.setBytes(2, CommonUtil.uuidToBytes(job.getJobId()));
            String stackTrace = null;
            try (
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    PrintWriter pw = new PrintWriter(baos)
            ) {
                throwable.printStackTrace(pw);
                pw.flush();
                stackTrace = baos.toString();
            }
            psOut.setString(3, stackTrace);
            psOut.executeUpdate();
            psJob.setBytes(1, CommonUtil.uuidToBytes(job.getJobId()));
            psJob.executeUpdate();
            connection.commit();
        }
    }

    public void insertMessage(Job job, String message) throws SQLException {
        insertMessage(job, message, JobMessageType.MESSAGE);
    }
    public void insertMessage(Job job, String message, JobMessageType type) throws SQLException {
        try (
                Connection connection = datasource.getConnection();
                PreparedStatement psOut = connection.prepareStatement(
                        "insert into job_output (job_output_id, job_id, output_type, output_data, message_time) " +
                                "values (?, ?, ?, ?, NOW())"
                )
        ) {
            psOut.setBytes(1, CommonUtil.uuidToBytes(CommonUtil.generateUUID()));
            psOut.setBytes(2, CommonUtil.uuidToBytes(job.getJobId()));
            psOut.setString(3, type.getCode());
            psOut.setString(4, message);
            psOut.executeUpdate();
        }
    }

    public JobRecord getJobRecord(String jobId) throws Exception {
        try (
                Connection connection = datasource.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        "select * from job where job_id = ?"
                )
        ) {
            ps.setBytes(1, CommonUtil.uuidToBytes(UUID.fromString(jobId)));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return parseJobRecord(rs);
                }
            }
        }
        return null;
    }

    public Collection<JobMessage> getJobMessages(String jobId) throws Exception {
        ArrayList<JobMessage> messages = new ArrayList<>();
        try (
                Connection connection = datasource.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        "select * from job_output where job_id = ? order by message_time"
                )
        ) {
            ps.setBytes(1, CommonUtil.uuidToBytes(UUID.fromString(jobId)));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    messages.add(new JobMessage(
                            CommonUtil.bytesToUUID(rs.getBytes("job_output_id")).toString(),
                            jobId,
                            JobMessageType.fromCode(rs.getString("output_type")),
                            rs.getString("output_data"),
                            rs.getTime("message_time")
                    ));
                }
            }
        }
        return messages;
    }

    public Collection<JobRecord> searchJobs(JobSearch searchCriteria) throws Exception {
        if (searchCriteria == null) {
            throw new IllegalArgumentException("searchCriteria must not be null");
        }
        StringBuilder sql = new StringBuilder();
        sql.append("select * from job where 1=1 ");
        if (searchCriteria.getFromDate() != null) {
            sql.append(" and submitted_time >= ? ");
        }
        if (searchCriteria.getToDate() != null) {
            sql.append(" and submitted_time <= ? ");
        }
        if (searchCriteria.getUsername() != null) {
            sql.append(" and job_owner = ? ");
        }
        if (searchCriteria.getSortField() != null) {
            sql.append(" order by ");
            if (searchCriteria.getSortField().equalsIgnoreCase("jobId")) {
                sql.append(" job_id");
            } else if (searchCriteria.getSortField().equalsIgnoreCase("jobClass")) {
                sql.append(" job_class");
            } else if (searchCriteria.getSortField().equalsIgnoreCase("submittedTime")) {
                sql.append(" submitted_time");
            } else if (searchCriteria.getSortField().equalsIgnoreCase("startTime")) {
                sql.append(" started_time");
            } else if (searchCriteria.getSortField().equalsIgnoreCase("endTime")) {
                sql.append(" finished_time");
            } else if (searchCriteria.getSortField().equalsIgnoreCase("status")) {
                sql.append(" case job_status when 'Q' then 1  when 'R' then 2  when 'F' then 3  when 'E' then 4 else 0 end");
            }
            sql.append(" ")
                    .append(searchCriteria.getSortOrder());
        }
        sql.append(" limit ?, ?");
        logger.info("SQL is {}", sql.toString());
        ArrayList<JobRecord> jobs = new ArrayList<>();
        try(
                Connection connection = datasource.getConnection();
                PreparedStatement ps = connection.prepareStatement(sql.toString())
        ){
            int pos = 1;
            if (searchCriteria.getFromDate() != null) {
                ps.setTimestamp(pos++, new java.sql.Timestamp(searchCriteria.getFromDate().getTime()));
            }
            if (searchCriteria.getToDate() != null) {
                ps.setTimestamp(pos++, new java.sql.Timestamp(searchCriteria.getToDate().getTime()));
            }
            if (searchCriteria.getUsername() != null) {
                ps.setInt(pos++, searchCriteria.getUserId());
            }
            ps.setInt(pos++, searchCriteria.getSkip());
            ps.setInt(pos++, searchCriteria.getPageSize());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    jobs.add(parseJobRecord(rs));
                }
            }
        }
        return jobs;
    }

    private JobRecord parseJobRecord(ResultSet rs) throws SQLException {
        JobRecord jobRecord = new JobRecord();
        jobRecord.setJobId(CommonUtil.bytesToUUID(rs.getBytes(1)));
        jobRecord.setJobOwner(rs.getInt(2));
        jobRecord.setJobClass(rs.getString(3));
        jobRecord.setSubmittedTime(rs.getTimestamp(4));
        jobRecord.setStartTime(rs.getTimestamp(5));
        jobRecord.setFinishedTime(rs.getTimestamp(6));
        jobRecord.setStatus(rs.getString(7));
        return  jobRecord;
    }

    public JobRecord getLastSuccessRunTime(String jobClass) throws SQLException {
        logger.debug("Getting last success run time for {}", jobClass);
        try (
                Connection connection = datasource.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        """
                            SELECT
                                *
                            FROM
                                job
                            WHERE
                                job_class = ?
                                AND job_status = 'D'
                            ORDER BY 
                                finished_time DESC
                            LIMIT 1
                            """
                )
        ) {
            ps.setString(1, jobClass);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return parseJobRecord(rs);
                }
            }
        }
        return null;
    }

    public boolean isJobExist(UUID uuid) throws SQLException {
        try (
                Connection connection = datasource.getConnection();
                PreparedStatement ps = connection.prepareStatement(
                        """
                            SELECT
                                1
                            FROM
                                job
                            WHERE
                                job_id = ?
                            """
                )
        ) {
            ps.setBytes(1, CommonUtil.uuidToBytes(uuid));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }


}
