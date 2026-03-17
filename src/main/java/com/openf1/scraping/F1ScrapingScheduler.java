package com.openf1.scraping;

import com.openf1.scraping.model.MeetingDocument;
import com.openf1.scraping.model.SessionDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Map;

/**
 * Hourly scheduler that refreshes meetings and sessions from the F1 official API.
 * Only active when openf1.scraping.enabled=true.
 */
@Component
@ConditionalOnProperty(name = "openf1.scraping.enabled", havingValue = "true")
public class F1ScrapingScheduler {

    private static final Logger log = LoggerFactory.getLogger(F1ScrapingScheduler.class);

    private final F1OfficialApiClient f1ApiClient;
    private final ReactiveMongoTemplate mongoTemplate;

    public F1ScrapingScheduler(F1OfficialApiClient f1ApiClient, ReactiveMongoTemplate mongoTemplate) {
        this.f1ApiClient = f1ApiClient;
        this.mongoTemplate = mongoTemplate;
    }

    @Scheduled(cron = "0 0 * * * *")
    public void refreshCurrentYear() {
        int year = LocalDate.now().getYear();
        log.info("Scraping F1 schedule for year {}", year);
        scrapeYear(year);
    }

    private void scrapeYear(int year) {
        f1ApiClient.fetchEvents(year)
                .flatMap(event -> {
                    MeetingDocument meeting = mapToMeeting(event, year);
                    String meetingId = (String) event.get("Id");

                    return upsertMeeting(meeting)
                            .thenMany(f1ApiClient.fetchSessions(meetingId))
                            .flatMap(sessionData -> {
                                SessionDocument session = mapToSession(sessionData, meeting);
                                return upsertSession(session);
                            });
                })
                .doOnComplete(() -> log.info("Scraping complete for year {}", year))
                .doOnError(e -> log.error("Scraping error for year {}: {}", year, e.getMessage()))
                .subscribe();
    }

    private MeetingDocument mapToMeeting(Map<String, Object> event, int year) {
        MeetingDocument doc = new MeetingDocument();
        doc.setMeetingName(getString(event, "Name"));
        doc.setMeetingOfficialName(getString(event, "OfficialName"));
        doc.setLocation(getString(event, "Location"));
        doc.setCountryCode(getString(event, "CountryCode"));
        doc.setCountryName(getString(event, "CountryName"));
        doc.setDateStart(getString(event, "StartDate"));
        doc.setDateEnd(getString(event, "EndDate"));
        doc.setYear(year);
        doc.setCircuitShortName(getString(event, "CircuitShortName"));
        doc.setCircuitType(getString(event, "CircuitType"));
        Object key = event.get("Key");
        if (key instanceof Number n) {
            doc.setMeetingKey(n.intValue());
        }
        return doc;
    }

    private SessionDocument mapToSession(Map<String, Object> sessionData, MeetingDocument meeting) {
        SessionDocument doc = new SessionDocument();
        doc.setSessionName(getString(sessionData, "Name"));
        doc.setSessionType(getString(sessionData, "Type"));
        doc.setDateStart(getString(sessionData, "StartDate"));
        doc.setDateEnd(getString(sessionData, "EndDate"));
        doc.setMeetingKey(meeting.getMeetingKey());
        doc.setCircuitKey(meeting.getCircuitKey());
        doc.setCircuitShortName(meeting.getCircuitShortName());
        doc.setCountryCode(meeting.getCountryCode());
        doc.setCountryName(meeting.getCountryName());
        doc.setLocation(meeting.getLocation());
        doc.setGmtOffset(meeting.getGmtOffset());
        doc.setYear(meeting.getYear());
        Object key = sessionData.get("Key");
        if (key instanceof Number n) {
            doc.setSessionKey(n.intValue());
        }
        return doc;
    }

    private reactor.core.publisher.Mono<MeetingDocument> upsertMeeting(MeetingDocument doc) {
        Query query = Query.query(Criteria.where("meeting_key").is(doc.getMeetingKey()));
        Update update = new Update()
                .set("meeting_name", doc.getMeetingName())
                .set("meeting_official_name", doc.getMeetingOfficialName())
                .set("location", doc.getLocation())
                .set("country_code", doc.getCountryCode())
                .set("country_name", doc.getCountryName())
                .set("date_start", doc.getDateStart())
                .set("date_end", doc.getDateEnd())
                .set("year", doc.getYear())
                .set("circuit_short_name", doc.getCircuitShortName())
                .set("circuit_type", doc.getCircuitType());
        return mongoTemplate.upsert(query, update, MeetingDocument.class).thenReturn(doc);
    }

    private reactor.core.publisher.Mono<SessionDocument> upsertSession(SessionDocument doc) {
        Query query = Query.query(Criteria.where("session_key").is(doc.getSessionKey()));
        Update update = new Update()
                .set("session_name", doc.getSessionName())
                .set("session_type", doc.getSessionType())
                .set("date_start", doc.getDateStart())
                .set("date_end", doc.getDateEnd())
                .set("meeting_key", doc.getMeetingKey())
                .set("circuit_short_name", doc.getCircuitShortName())
                .set("country_code", doc.getCountryCode())
                .set("country_name", doc.getCountryName())
                .set("location", doc.getLocation())
                .set("year", doc.getYear());
        return mongoTemplate.upsert(query, update, SessionDocument.class).thenReturn(doc);
    }

    private String getString(Map<String, Object> map, String key) {
        Object val = map.get(key);
        return val != null ? val.toString() : null;
    }
}
