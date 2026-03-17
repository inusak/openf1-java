package com.openf1.scraping.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

@Document(collection = "meetings")
public class MeetingDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    @Field("meeting_key")
    private Integer meetingKey;

    @Field("meeting_name")
    private String meetingName;

    @Field("meeting_official_name")
    private String meetingOfficialName;

    private String location;

    @Field("country_key")
    private Integer countryKey;

    @Field("country_code")
    private String countryCode;

    @Field("country_name")
    private String countryName;

    @Field("country_flag")
    private String countryFlag;

    @Field("circuit_key")
    private Integer circuitKey;

    @Field("circuit_short_name")
    private String circuitShortName;

    @Field("circuit_type")
    private String circuitType;

    @Field("date_start")
    private String dateStart;

    @Field("date_end")
    private String dateEnd;

    private Integer year;

    @Field("gmt_offset")
    private String gmtOffset;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public Integer getMeetingKey() { return meetingKey; }
    public void setMeetingKey(Integer meetingKey) { this.meetingKey = meetingKey; }
    public String getMeetingName() { return meetingName; }
    public void setMeetingName(String meetingName) { this.meetingName = meetingName; }
    public String getMeetingOfficialName() { return meetingOfficialName; }
    public void setMeetingOfficialName(String meetingOfficialName) { this.meetingOfficialName = meetingOfficialName; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public Integer getCountryKey() { return countryKey; }
    public void setCountryKey(Integer countryKey) { this.countryKey = countryKey; }
    public String getCountryCode() { return countryCode; }
    public void setCountryCode(String countryCode) { this.countryCode = countryCode; }
    public String getCountryName() { return countryName; }
    public void setCountryName(String countryName) { this.countryName = countryName; }
    public String getCountryFlag() { return countryFlag; }
    public void setCountryFlag(String countryFlag) { this.countryFlag = countryFlag; }
    public Integer getCircuitKey() { return circuitKey; }
    public void setCircuitKey(Integer circuitKey) { this.circuitKey = circuitKey; }
    public String getCircuitShortName() { return circuitShortName; }
    public void setCircuitShortName(String circuitShortName) { this.circuitShortName = circuitShortName; }
    public String getCircuitType() { return circuitType; }
    public void setCircuitType(String circuitType) { this.circuitType = circuitType; }
    public String getDateStart() { return dateStart; }
    public void setDateStart(String dateStart) { this.dateStart = dateStart; }
    public String getDateEnd() { return dateEnd; }
    public void setDateEnd(String dateEnd) { this.dateEnd = dateEnd; }
    public Integer getYear() { return year; }
    public void setYear(Integer year) { this.year = year; }
    public String getGmtOffset() { return gmtOffset; }
    public void setGmtOffset(String gmtOffset) { this.gmtOffset = gmtOffset; }
}
