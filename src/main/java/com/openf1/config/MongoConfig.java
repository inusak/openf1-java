package com.openf1.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.config.EnableReactiveMongoAuditing;
import org.springframework.data.mongodb.repository.config.EnableReactiveMongoRepositories;

@Configuration
@EnableReactiveMongoRepositories(basePackages = "com.openf1")
@EnableReactiveMongoAuditing
public class MongoConfig {
    // Connection is configured via spring.data.mongodb.uri in application.properties
}
