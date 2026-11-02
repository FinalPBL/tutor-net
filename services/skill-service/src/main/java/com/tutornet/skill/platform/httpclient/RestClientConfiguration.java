package com.tutornet.skill.platform.httpclient;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.skill.platform.configuration.HttpClientProperties;
import com.tutornet.skill.platform.context.RequestContextHolder;
import java.net.http.HttpClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
public class RestClientConfiguration {
    @Bean
    @ConditionalOnMissingBean
    RestClient.Builder restClientBuilder() {
        return RestClient.builder();
    }

    @Bean
    RestClient platformRestClient(
            RestClient.Builder builder, HttpClientProperties properties, ObjectMapper objectMapper) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());

        return builder.requestFactory(requestFactory)
                .requestInterceptor((request, body, execution) -> {
                    RequestContextHolder.current().ifPresent(context -> {
                        request.getHeaders().set("X-Request-Id", context.requestId());
                        request.getHeaders().set("X-Correlation-Id", context.correlationId());
                    });
                    return execution.execute(request, body);
                })
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
                    ProblemDetail problem = null;
                    try {
                        problem = objectMapper.readValue(response.getBody(), ProblemDetail.class);
                    } catch (Exception ignored) {
                        /* preserve status even when remote body is not ProblemDetail */
                    }
                    throw new RemoteServiceException(response.getStatusCode(), problem);
                })
                .build();
    }
}
