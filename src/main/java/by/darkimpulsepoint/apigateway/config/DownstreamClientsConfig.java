package by.darkimpulsepoint.apigateway.config;

import by.darkimpulsepoint.apigateway.client.DownstreamProperties;
import by.darkimpulsepoint.apigateway.service.RegistrationProperties;
import io.netty.channel.ChannelOption;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

@Configuration
@EnableConfigurationProperties({DownstreamProperties.class, RegistrationProperties.class})
public class DownstreamClientsConfig {

    @Bean
    public WebClient authServiceWebClient(WebClient.Builder builder, DownstreamProperties properties) {
        return client(builder, properties.authServiceUrl(), properties);
    }

    @Bean
    public WebClient userServiceWebClient(WebClient.Builder builder, DownstreamProperties properties) {
        return client(builder, properties.userServiceUrl(), properties);
    }

    private static WebClient client(WebClient.Builder builder, String baseUrl, DownstreamProperties properties) {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) properties.connectTimeout().toMillis())
                .responseTimeout(properties.readTimeout());
        return builder.clone()
                .baseUrl(baseUrl)
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }
}
