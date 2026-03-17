package com.openf1.scraping;

import com.openf1.scraping.model.SessionDocument;
import org.springframework.data.mongodb.repository.ReactiveMongoRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

@Repository
public interface SessionRepository extends ReactiveMongoRepository<SessionDocument, String> {
    Mono<SessionDocument> findBySessionKey(Integer sessionKey);
}
