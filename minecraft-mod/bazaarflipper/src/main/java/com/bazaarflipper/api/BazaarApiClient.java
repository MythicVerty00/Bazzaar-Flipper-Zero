package com.bazaarflipper.api;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Fetches live Bazaar product data from the public Hypixel API v2 endpoint.
 * Requires no API key and uses only the JDK standard HttpClient and bundled Gson.
 */
public class BazaarApiClient {
    public static final String BAZAAR_ENDPOINT = "https://api.hypixel.net/v2/skyblock/bazaar";

    private final HttpClient httpClient;
    private final Gson gson;
    private final URI endpoint;

    public BazaarApiClient() {
        this(URI.create(BAZAAR_ENDPOINT));
    }

    public BazaarApiClient(URI endpoint) {
        this.endpoint = endpoint;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.gson = new GsonBuilder().create();
    }

    public BazaarApiResponse fetchAllProducts() throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(endpoint)
                .timeout(Duration.ofSeconds(15))
                .header("Accept", "application/json")
                .header("User-Agent", "BazaarFlipAssistant-Fabric/1.0.0")
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("Hypixel Bazaar API returned HTTP " + response.statusCode());
        }

        BazaarApiResponse parsed = gson.fromJson(response.body(), BazaarApiResponse.class);
        if (parsed == null || !parsed.success()) {
            throw new IOException("Hypixel Bazaar API returned an invalid or unsuccessful payload");
        }
        return parsed;
    }
}
