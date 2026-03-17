package com.openf1.livetiming;

import com.openf1.livetiming.collections.CollectionProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Routes incoming SignalR topic messages to the appropriate CollectionProcessor,
 * then persists resulting documents to MongoDB.
 */
@Component
public class MessageProcessor {

    private static final Logger log = LoggerFactory.getLogger(MessageProcessor.class);

    private final Map<String, List<CollectionProcessor>> processorsByTopic;
    private final ReactiveMongoTemplate mongoTemplate;

    public MessageProcessor(List<CollectionProcessor> processors, ReactiveMongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
        this.processorsByTopic = processors.stream()
                .collect(Collectors.groupingBy(CollectionProcessor::getTopic));

        log.info("Registered {} collection processors for {} topics",
                processors.size(), processorsByTopic.size());
    }

    public void process(String topic, Integer sessionKey, Integer meetingKey,
                        String timestamp, Object payload) {
        List<CollectionProcessor> processors = processorsByTopic.get(topic);
        if (processors == null || processors.isEmpty()) {
            log.trace("No processor registered for topic: {}", topic);
            return;
        }

        for (CollectionProcessor processor : processors) {
            processor.process(sessionKey, meetingKey, timestamp, payload)
                    .flatMap(doc -> mongoTemplate.insert(doc, processor.getCollectionName()))
                    .doOnError(e -> log.error("Error persisting to {}: {}", processor.getCollectionName(), e.getMessage()))
                    .onErrorResume(e -> Flux.empty())
                    .subscribe();
        }
    }
}
