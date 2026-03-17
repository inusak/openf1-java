package com.openf1.livetiming.collections.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;
import java.util.Map;

/**
 * Generic live timing document stored in MongoDB.
 */
public class LiveDocument {

    @Id
    private String id;

    @Field("session_key")
    private Integer sessionKey;

    @Field("meeting_key")
    private Integer meetingKey;

    @Field("date")
    private String date;

    @Field("driver_number")
    private Integer driverNumber;

    private Map<String, Object> data;

    @Field("ingested_at")
    private Instant ingestedAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public Integer getSessionKey() { return sessionKey; }
    public void setSessionKey(Integer sessionKey) { this.sessionKey = sessionKey; }
    public Integer getMeetingKey() { return meetingKey; }
    public void setMeetingKey(Integer meetingKey) { this.meetingKey = meetingKey; }
    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public Integer getDriverNumber() { return driverNumber; }
    public void setDriverNumber(Integer driverNumber) { this.driverNumber = driverNumber; }
    public Map<String, Object> getData() { return data; }
    public void setData(Map<String, Object> data) { this.data = data; }
    public Instant getIngestedAt() { return ingestedAt; }
    public void setIngestedAt(Instant ingestedAt) { this.ingestedAt = ingestedAt; }
}
