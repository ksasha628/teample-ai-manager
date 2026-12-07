package com.teample.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.UUID;

@Service
public class SupabaseAccountAdmin {
    private final String url;
    private final String key;
    public SupabaseAccountAdmin(@Value("${SUPABASE_URL:}") String url, @Value("${SUPABASE_SERVICE_ROLE_KEY:}") String key) {
        this.url = url.replaceAll("/+$", ""); this.key = key;
    }
    public boolean configured() { return url.startsWith("https://") && !key.isBlank(); }
    public void delete(String userId) {
        if (!configured()) throw new IllegalStateException("Supabase admin configuration required.");
        UUID.fromString(userId);
        HttpRequest request = HttpRequest.newBuilder(URI.create(url + "/auth/v1/admin/users/" + userId))
                .timeout(Duration.ofSeconds(20)).header("apikey", key).header("Authorization", "Bearer " + key)
                .header("Content-Type", "application/json").DELETE().build();
        try {
            int status = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
                    .send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status != 404 && (status < 200 || status >= 300)) throw new IllegalStateException("Auth deletion must be retried.");
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException("Auth deletion interrupted."); }
        catch (java.io.IOException e) { throw new IllegalStateException("Auth deletion must be retried."); }
    }
}
