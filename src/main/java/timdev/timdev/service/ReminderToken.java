package timdev.timdev.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ReminderToken {
    private ReminderToken() {}

    public static String load(String configured) throws IOException {
        Path local = Path.of("../MTProto-Telethon/secrets/maintenance.reminder.token");
        return configured.isBlank() && Files.isRegularFile(local)
                ? Files.readString(local).strip() : configured.strip();
    }
}
