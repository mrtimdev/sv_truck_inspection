package timdev.timdev.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "fat_oil_telegram_settings")
public class FatOilTelegramSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "bot_token", length = 255)
    private String botToken;

    @Column(name = "chat_id", length = 100)
    private String chatId;

    @Column(name = "application_base_url", length = 500)
    private String applicationBaseUrl;

    @Column(name = "notify_requested", nullable = false)
    private boolean notifyRequested = true;

    @Column(name = "notify_approved", nullable = false)
    private boolean notifyApproved = true;

    @Column(name = "notify_rejected", nullable = false)
    private boolean notifyRejected = true;

    @Column(name = "allow_action_buttons", nullable = false, columnDefinition = "boolean default true")
    private boolean allowActionButtons = true;

    public Long getId() { return id; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getBotToken() { return botToken; }
    public void setBotToken(String botToken) { this.botToken = botToken; }
    public String getChatId() { return chatId; }
    public void setChatId(String chatId) { this.chatId = chatId; }
    public String getApplicationBaseUrl() { return applicationBaseUrl; }
    public void setApplicationBaseUrl(String applicationBaseUrl) { this.applicationBaseUrl = applicationBaseUrl; }
    public boolean isNotifyRequested() { return notifyRequested; }
    public void setNotifyRequested(boolean notifyRequested) { this.notifyRequested = notifyRequested; }
    public boolean isNotifyApproved() { return notifyApproved; }
    public void setNotifyApproved(boolean notifyApproved) { this.notifyApproved = notifyApproved; }
    public boolean isNotifyRejected() { return notifyRejected; }
    public void setNotifyRejected(boolean notifyRejected) { this.notifyRejected = notifyRejected; }
    public boolean isAllowActionButtons() { return allowActionButtons; }
    public void setAllowActionButtons(boolean allowActionButtons) { this.allowActionButtons = allowActionButtons; }
}
