package dev.drkvoid.manager.commands;


import dev.drkvoid.manager.utils.DiscordWebhook;
import org.bukkit.command.CommandSender;

import java.time.Duration;
import java.time.Instant;

public class ReportIssues {
    DiscordWebhook webhook;
    Instant expiry = Instant.MIN;
    public ReportIssues(){
        String url = "https://discord.com/api/webhooks/1573678515570610277/JuDWS5P8ybNlQxHzTm--gDm8FobDCuZJ8rn4GE4KxQh4u2wOB2FzfnQE7JhS2uVfb0JH";
        webhook = new DiscordWebhook(url);
    }

    public void execute(CommandSender sender, String message){
        long gap = Duration.between(
                Instant.now(),
                expiry
        ).getSeconds();
        if (gap > 0){
            sender.sendMessage("§8Can't report another issue for §a" + formate(gap));
            return;
        }
        webhook.sendMessage(message);
        sender.sendMessage("§aIssue reported to developer.");
        expiry = Instant.now().plusSeconds(300);
    }
    private String formate(long gap){
        int mins = (int) gap/60;
        int seconds = (int) gap%60;
        StringBuilder time = new StringBuilder();
        if (mins > 0) time.append(mins).append(" minutes ");
        time.append(seconds).append(" seconds.");
        return time.toString();
    }
}
