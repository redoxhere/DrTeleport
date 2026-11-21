package dev.drkvoid.manager.utils;

import org.bukkit.Bukkit;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class DiscordWebhook {

    private final HttpClient client = HttpClient.newHttpClient();
    private final String webhookUrl;

    public DiscordWebhook(String webhookUrl) {
        this.webhookUrl = webhookUrl;
    }

    public void sendMessage(String message) {
        String json = """
                {"content": "%s"}
                """.formatted(message);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(webhookUrl))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();

        client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> {
                    if (response.statusCode() < 200 ||
                            response.statusCode() >= 300) {
                        Bukkit.getLogger().warning(
                                "Discord webhook failed: " + response.statusCode()
                        );
                    }
                })
                .exceptionally(e -> {
                    Bukkit.getLogger().severe(
                            "Webhook error: " + e.getMessage()
                    );
                    return null;
                });
    }
}