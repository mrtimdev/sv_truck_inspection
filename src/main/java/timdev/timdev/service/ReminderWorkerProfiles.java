package timdev.timdev.service;

import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class ReminderWorkerProfiles {
    private final RestClient worker;

    public ReminderWorkerProfiles(RestClient reminderWorkerClient) {
        this.worker = reminderWorkerClient;
    }

    @Bean
    static RestClient reminderWorkerClient(@Value("${maintenance.reminder.token:}") String configured,
            @Value("${maintenance.reminder.worker-port:8091}") int port) throws IOException {
        var transport = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        transport.setReadTimeout(Duration.ofSeconds(15));
        return RestClient.builder().baseUrl("http://127.0.0.1:" + port).requestFactory(transport)
                .defaultHeader("X-Reminder-Token", ReminderToken.load(configured)).build();
    }

    public record Profile(String name, String username) {}

    public Map<String, Profile> byPhone(List<String> phones) {
        var profiles = new HashMap<String, Profile>();
        for (int start = 0; start < phones.size(); start += 500) {
            var batch = phones.subList(start, Math.min(start + 500, phones.size()));
            try {
                var result = worker.post().uri("/internal/export-profiles").contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("phones", batch)).retrieve().body(new ParameterizedTypeReference<Map<String, Profile>>() {});
                if (result != null) profiles.putAll(result);
            } catch (RestClientException unavailable) {
                break;
            }
        }
        return profiles;
    }
}
