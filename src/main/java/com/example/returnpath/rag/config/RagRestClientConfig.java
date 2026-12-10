package com.example.returnpath.rag.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Configures Spring HTTP clients and binds RAG/Gemini configuration properties.
 */
@Configuration
@EnableConfigurationProperties({GeminiProperties.class, RagProperties.class})
public class RagRestClientConfig {

    @Bean
    public RestClient geminiRestClient(GeminiProperties geminiProperties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(geminiProperties.getClient().getConnectTimeoutMs());
        requestFactory.setReadTimeout(geminiProperties.getClient().getReadTimeoutMs());

        return RestClient.builder()
                .baseUrl(geminiProperties.getApi().getBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }
}
