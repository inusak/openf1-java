package com.openf1.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

import static com.openf1.config.CacheConfig.PROXY_CACHE;

/**
 * Proxies requests to api.openf1.org, handles "latest" key resolution, and caches results.
 */
@Service
public class ProxyService {

    private static final Logger log = LoggerFactory.getLogger(ProxyService.class);

    private final WebClient webClient;
    private final LatestKeyService latestKeyService;
    private final CacheManager cacheManager;

    public ProxyService(@Qualifier("openF1WebClient") WebClient webClient,
                        LatestKeyService latestKeyService,
                        CacheManager cacheManager) {
        this.webClient = webClient;
        this.latestKeyService = latestKeyService;
        this.cacheManager = cacheManager;
    }

    @SuppressWarnings("unchecked")
    public Mono<List<Map<String, Object>>> proxy(String collection, MultiValueMap<String, String> params) {
        return resolveLatestKeys(params)
                .flatMap(resolvedParams -> {
                    String cacheKey = collection + "?" + toQueryString(resolvedParams);
                    Cache cache = cacheManager.getCache(PROXY_CACHE);

                    if (cache != null) {
                        Cache.ValueWrapper cached = cache.get(cacheKey);
                        if (cached != null) {
                            log.debug("Cache hit: {}", cacheKey);
                            return Mono.just((List<Map<String, Object>>) cached.get());
                        }
                    }

                    return fetchFromUpstream(collection, resolvedParams)
                            .doOnSuccess(result -> {
                                if (cache != null && result != null) {
                                    cache.put(cacheKey, result);
                                }
                            });
                });
    }

    private Mono<MultiValueMap<String, String>> resolveLatestKeys(MultiValueMap<String, String> params) {
        boolean hasLatestSession = params.containsKey("session_key")
                && params.getFirst("session_key") != null
                && "latest".equalsIgnoreCase(params.getFirst("session_key"));
        boolean hasLatestMeeting = params.containsKey("meeting_key")
                && params.getFirst("meeting_key") != null
                && "latest".equalsIgnoreCase(params.getFirst("meeting_key"));

        if (!hasLatestSession && !hasLatestMeeting) {
            return Mono.just(params);
        }

        org.springframework.util.LinkedMultiValueMap<String, String> mutable =
                new org.springframework.util.LinkedMultiValueMap<>(params);

        Mono<Void> sessionResolution = Mono.empty();
        Mono<Void> meetingResolution = Mono.empty();

        if (hasLatestSession) {
            sessionResolution = latestKeyService.resolveLatestSessionKey()
                    .doOnSuccess(key -> mutable.set("session_key", String.valueOf(key)))
                    .then();
        }
        if (hasLatestMeeting) {
            meetingResolution = latestKeyService.resolveLatestMeetingKey()
                    .doOnSuccess(key -> mutable.set("meeting_key", String.valueOf(key)))
                    .then();
        }

        return Mono.when(sessionResolution, meetingResolution).thenReturn(mutable);
    }

    @SuppressWarnings("unchecked")
    private Mono<List<Map<String, Object>>> fetchFromUpstream(String collection,
                                                               MultiValueMap<String, String> params) {
        org.springframework.util.LinkedMultiValueMap<String, String> upstreamParams =
                new org.springframework.util.LinkedMultiValueMap<>(params);
        upstreamParams.remove("csv");

        String uri = UriComponentsBuilder.fromPath("/" + collection)
                .queryParams(upstreamParams)
                .build()
                .toUriString();

        log.debug("Fetching upstream: {}", uri);

        return webClient.get()
                .uri(uri)
                .retrieve()
                .bodyToFlux(Map.class)
                .map(m -> (Map<String, Object>) m)
                .collectList()
                .doOnSuccess(r -> log.debug("Upstream returned {} records for {}", r.size(), collection))
                .doOnError(e -> log.error("Upstream error for {}: {}", collection, e.getMessage()));
    }

    private String toQueryString(MultiValueMap<String, String> params) {
        return UriComponentsBuilder.newInstance()
                .queryParams(params)
                .build()
                .getQuery();
    }
}
