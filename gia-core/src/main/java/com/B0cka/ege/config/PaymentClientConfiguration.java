package com.B0cka.ege.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

@Configuration
@EnableConfigurationProperties(PaymentIntegrationProperties.class)
class PaymentClientConfiguration {

    @Bean
    RestClient paymentRestClient(PaymentIntegrationProperties properties) {
        var settings = properties.service();
        var javaHttpClient = HttpClient.newBuilder()
                .connectTimeout(settings.connectTimeout())
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        var requestFactory = new JdkClientHttpRequestFactory(javaHttpClient);
        requestFactory.setReadTimeout(settings.readTimeout());

        return RestClient.builder()
                .baseUrl(settings.url().toString())
                .requestFactory(requestFactory)
                .defaultHeader(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + settings.token()
                )
                .build();
    }
}
