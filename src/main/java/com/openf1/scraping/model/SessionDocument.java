package com.openf1.scraping.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

@Document(collection = "sessions")
public class SessionDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    @Field("session_key")
    private Integer sessionKey;

    @Field("session_type")
    private String sessionType;

    @Field("session_name")
    private String sessionName;

    @Field("date_start")
    private String dateStart;

    @Field("date_end")
    private String dateEnd;

    @Field("meeting_key")
    private Integer meetingKey;

    @Field("circuit_key")
    private Integer circuitKey;

    @Field("circuit_short_name")
    private String circuitShortName;

    @Field("country_key")
    private Integer countryKey;

    @Field("country_code")
    private String countryCode;

    @Field("country_name")
    private String countryName;

    private String location;

    @Field("gmt_offset")
    private String gmtOffset;

    private Integer year;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public Integer getSessionKey() { return sessionKey; }
    public void setSessionKey(Integer sessionKey) { this.sessionKey = sessionKey; }
    public String getSessionType() { return sessionType; }
    public void setSessionType(String sessionType) { this.sessionType = sessionType; }
    public String getSessionName() { return sessionName; }
    public void setSessionName(String sessionName) { this.sessionName = sessionName; }
    public String getDateStart() { return dateStart; }
    public void setDateStart(String dateStart) { this.dateStart = dateStart; }
    public String getDateEnd() { return dateEnd; }
    public void setDateEnd(String dateEnd) { this.dateEnd = dateEnd; }
    public Integer getMeetingKey() { return meetingKey; }
    public void setMeetingKey(Integer meetingKey) { this.meetingKey = meetingKey; }
    public Integer getCircuitKey() { return circuitKey; }
    public void setCircuitKey(Integer circuitKey) { this.circuitKey = circuitKey; }
    public String getCircuitShortName() { return circuitShortName; }
    public void setCircuitShortName(String circuitShortName) { this.circuitShortName = circuitShortName; }
    public Integer getCountryKey() { return countryKey; }
    public void setCountryKey(Integer countryKey) { this.countryKey = countryKey; }
    public String getCountryCode() { return countryCode; }
    public void setCountryCode(String countryCode) { this.countryCode = countryCode; }
    public String getCountryName() { return countryName; }
    public void setCountryName(String countryName) { this.countryName = countryName; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getGmtOffset() { return gmtOffset; }
    public void setGmtOffset(String gmtOffset) { this.gmtOffset = gmtOffset; }
    public Integer getYear() { return year; }
    public void setYear(Integer year) { this.year = year; }
}
