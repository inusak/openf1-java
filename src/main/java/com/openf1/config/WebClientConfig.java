package com.openf1.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientConfig {

    @Value("${openf1.upstream.base-url}")
    private String upstreamBaseUrl;

    @Bean
    public WebClient openF1WebClient(WebClient.Builder builder) {
        return builder
                .baseUrl(upstreamBaseUrl)
                .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(10 * 1024 * 1024))
                .build();
    }
}
