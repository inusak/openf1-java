package com.openf1.livetiming.collections;

import reactor.core.publisher.Flux;

import java.util.Map;

/**
 * Contract for all live timing collection processors.
 * Each processor handles one topic from the SignalR feed and emits
 * documents to be persisted to MongoDB.
 */
public interface CollectionProcessor {

    /**
     * The SignalR topic this processor handles.
     */
    String getTopic();

    /**
     * The MongoDB collection name to store documents in.
     */
    String getCollectionName();

    /**
     * Process a raw message payload and return a stream of documents to persist.
     *
     * @param sessionKey  current session key
     * @param meetingKey  current meeting key
     * @param timestamp   message timestamp (UTC ISO string)
     * @param payload     raw message data
     */
    Flux<Map<String, Object>> process(Integer sessionKey, Integer meetingKey,
                                      String timestamp, Object payload);
}
