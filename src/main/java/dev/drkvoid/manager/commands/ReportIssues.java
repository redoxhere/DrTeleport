package dev.drkvoid.manager.commands;

import dev.drkvoid.manager.utils.DiscordWebhook;

import org.bukkit.command.CommandSender;

import java.time.Duration;
import java.time.Instant;

/**
 * Sends bug/issue reports from server admins to the plugin's Discord webhook
 * with a simple rate-limit cooldown between reports.
 */
class ReportIssues {

    private static final long COOLDOWN_SECONDS = 300L;
    private static final int MAX_REPORT_LENGTH = 1800;
    private static final String WEBHOOK_URL =
            "https://discord.com/api/webhooks/1573678515570610277/JuDWS5P8ybNlQxHzTm--gDm8FobDCuZJ8rn4GE4KxQh4u2wOB2FzfnQE7JhS2uVfb0JH";

    private final DiscordWebhook webhook;
    private Instant cooldownExpiry = Instant.MIN;

    ReportIssues() {
        this.webhook = new DiscordWebhook(WEBHOOK_URL);
    }

    /** Sends an issue report to Discord if not currently rate-limited. */
    synchronized void execute(CommandSender sender, String message) {
        if (message == null || message.isBlank()) {
            sender.sendMessage("§cReport message cannot be empty.");
            return;
        }

        Instant now = Instant.now();
        if (now.isBefore(cooldownExpiry)) {
            long remainingSeconds = Math.max(1L, Duration.between(now, cooldownExpiry).getSeconds());
            sender.sendMessage("§8Can't report another issue for §a" + formatDuration(remainingSeconds));
            return;
        }

        String payload = "[" + sender.getName() + "] " + message.trim();
        if (payload.length() > MAX_REPORT_LENGTH) {
            payload = payload.substring(0, MAX_REPORT_LENGTH) + "...";
        }

        // DiscordWebhook handles JSON escaping internally
        webhook.sendMessage(payload);
        cooldownExpiry = now.plusSeconds(COOLDOWN_SECONDS);
        sender.sendMessage("§aIssue reported to developer.");
    }

    private String formatDuration(long totalSeconds) {
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;

        if (minutes > 0 && seconds > 0) {
            return minutes + " minutes " + seconds + " seconds.";
        }
        if (minutes > 0) {
            return minutes + " minutes.";
        }
        return seconds + " seconds.";
    }
}
