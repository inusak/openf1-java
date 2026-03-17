package com.openf1.scraping;

import com.openf1.scraping.model.MeetingDocument;
import org.springframework.data.mongodb.repository.ReactiveMongoRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

@Repository
public interface MeetingRepository extends ReactiveMongoRepository<MeetingDocument, String> {
    Mono<MeetingDocument> findByMeetingKey(Integer meetingKey);
}
