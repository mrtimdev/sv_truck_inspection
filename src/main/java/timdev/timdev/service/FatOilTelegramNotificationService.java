package timdev.timdev.service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import timdev.timdev.entity.FatOilServiceRequest;
import timdev.timdev.entity.FatOilTelegramSetting;
import timdev.timdev.repository.FatOilTelegramSettingRepository;
import timdev.timdev.repository.FatOilServiceRequestRepository;

@Service
public class FatOilTelegramNotificationService {

    private static final Logger log = LoggerFactory.getLogger(FatOilTelegramNotificationService.class);
    private final FatOilTelegramSettingRepository repository;
    private final FatOilServiceRequestRepository requestRepository;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public FatOilTelegramNotificationService(FatOilTelegramSettingRepository repository,
            FatOilServiceRequestRepository requestRepository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.requestRepository = requestRepository;
        this.objectMapper = objectMapper;
    }

    public FatOilTelegramSetting getSetting() {
        return repository.findFirstByOrderByIdAsc().orElseGet(FatOilTelegramSetting::new);
    }

    public FatOilTelegramSetting save(boolean enabled, String botToken, String chatId, String applicationBaseUrl,
            boolean notifyRequested, boolean notifyApproved, boolean notifyRejected, boolean allowActionButtons) {
        FatOilTelegramSetting setting = getSetting();
        String normalizedToken = botToken == null ? "" : botToken.trim();
        if (!normalizedToken.isEmpty()) {
            if (!normalizedToken.matches("[0-9]{6,}:[A-Za-z0-9_-]{20,}")) {
                throw new IllegalArgumentException("The Telegram bot token format is invalid.");
            }
            setting.setBotToken(normalizedToken);
        }
        String normalizedChatId = chatId == null ? "" : chatId.trim();
        if (enabled && (setting.getBotToken() == null || setting.getBotToken().isBlank())) {
            throw new IllegalArgumentException("Bot token is required when Telegram notifications are enabled.");
        }
        if (enabled && normalizedChatId.isBlank()) {
            throw new IllegalArgumentException("Chat ID is required when Telegram notifications are enabled.");
        }
        if (normalizedChatId.length() > 100) {
            throw new IllegalArgumentException("Chat ID must be 100 characters or fewer.");
        }
        String normalizedBaseUrl = applicationBaseUrl == null ? "" : applicationBaseUrl.trim();
        while (normalizedBaseUrl.endsWith("/")) {
            normalizedBaseUrl = normalizedBaseUrl.substring(0, normalizedBaseUrl.length() - 1);
        }
        if (enabled && !normalizedBaseUrl.matches("https?://.+")) {
            throw new IllegalArgumentException("A valid application base URL is required for Telegram action buttons.");
        }
        setting.setEnabled(enabled);
        setting.setChatId(normalizedChatId);
        setting.setApplicationBaseUrl(normalizedBaseUrl);
        setting.setNotifyRequested(notifyRequested);
        setting.setNotifyApproved(notifyApproved);
        setting.setNotifyRejected(notifyRejected);
        setting.setAllowActionButtons(allowActionButtons);
        return repository.save(setting);
    }

    public void notifyRequested(FatOilServiceRequest request) {
        FatOilTelegramSetting setting = activeSetting();
        if (setting == null || !setting.isNotifyRequested())
            return;
        queueAfterCommit(setting, requestMessage(request), actionKeyboard(setting, request, true),
                null, request.getId());
    }

    public void notifyApproved(FatOilServiceRequest request) {
        FatOilTelegramSetting setting = activeSetting();
        if (setting == null || !setting.isNotifyApproved())
            return;
        boolean typeGreasing = request.getType() == timdev.timdev.enums.FatOilRequestType.FATS;
        queueAfterCommit(setting,
                "✅ " + (typeGreasing ? "GREASING" : "ENGINE OIL CHANGE") + " REQUEST APPROVED\n\n"
                        + requestSummary(request)
                        + "\nApproved by: " + request.getApprovedBy().fullName()
                        + "\nComment: " + safe(request.getApprovalComment()),
                actionKeyboard(setting, request, false),
                request.getTelegramMessageId(), null);
    }

    public void notifyRejected(FatOilServiceRequest request) {
        FatOilTelegramSetting setting = activeSetting();
        if (setting == null || !setting.isNotifyRejected())
            return;
        boolean typeGreasing = request.getType() == timdev.timdev.enums.FatOilRequestType.FATS;
        queueAfterCommit(setting,
                "❌ " + (typeGreasing ? "GREASING" : "ENGINE OIL CHANGE") + " REQUEST REJECTED\n\n"
                        + requestSummary(request)
                        + "\nRejected by: " + request.getRejectedBy().fullName()
                        + "\nReason: " + safe(request.getRejectionReason()),
                actionKeyboard(setting, request, false),
                request.getTelegramMessageId(), null);
    }

    public void notifyUpdated(FatOilServiceRequest request) {
        FatOilTelegramSetting setting = activeSetting();
        if (setting == null || !setting.isNotifyRequested())
            return;
        queueAfterCommit(setting, requestMessage(request), actionKeyboard(setting, request, true),
                request.getTelegramMessageId(), null);
    }

    public void notifyDeleted(FatOilServiceRequest request, timdev.timdev.entity.User deletedBy) {
        FatOilTelegramSetting setting = activeSetting();
        if (setting == null || !setting.isNotifyRequested())
            return;
        request.setUpdatedBy(deletedBy);
        queueAfterCommit(setting, deletedRequestMessage(request), null, request.getTelegramMessageId(), null);
    }

    private String deletedRequestMessage(FatOilServiceRequest request) {
        boolean greasing = request.getType() == timdev.timdev.enums.FatOilRequestType.FATS;
        String title = greasing
                ? "Request Deleted Greasing បាញ់ខ្លាញ់"
                : "Request Deleted Engine Oil Change ប្តូរប្រេងម៉ាស៊ីន";
        return "<b>" + title + "</b>\n"
                + "━━━━━━━━━━━━━━━━━━\n"
                + ". <b>លេខឡាន:</b> " + safe(request.getTruck().getLicensePlate()) + "\n"
                + ". <b>ឡានគ្រប់គ្រងដោយយានដ្ឋាន:</b> " + safe(resolveGroupLabel(request.getTruck().getGroupName()))
                + "\n"
                + ". <b>គីឡូដែលលើស:</b> " + number(requestRemainingKm(request)) + "\n"
                + ". <b>គីឡូស្នើរត្រូវរត់:</b> " + number(request.getKmForNextDestination())
                + " គីឡូម៉ែត្រ\n"
                + ". <b>ហេតុផល:</b> " + safe(request.getReason()) + "\n"
                + "━━━━━━━━━━━━━━━━━━\n"
                + ". <b>លុបដោយ:</b> " + safe(request.getUpdatedBy().fullName()) + "\n"
                + ". <b>ពេលវេលាលុប:</b> "
                + request.getUpdatedAt().format(DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm:ss a"));
    }

    private String resolveGroupLabel(String groupName) {
        if ("រថយន្តផ្នែកការរ៉ាស់ព្រៃស".equals(groupName)) {
            return "យានដ្ឋានព្រៃស";
        }
        if ("រថយន្តផ្នែកការរ៉ាស់បាគូ".equals(groupName)) {
            return "យានដ្ឋានបាគូ";
        }
        return groupName;
    }

    private String requestMessage(FatOilServiceRequest request) {
        String serviceTitle = request.getType() == timdev.timdev.enums.FatOilRequestType.FATS
                ? "Greasing បាញ់ខ្លាញ់"
                : "Greasing ប្តូរប្រេងម៉ាស៊ីន";
        String serviceLabel = request.getType() == timdev.timdev.enums.FatOilRequestType.FATS
                ? "Greasing បាញ់ខ្លាញ់"
                : "Engine Oil Change ប្តូរប្រេងម៉ាស៊ីន";
        StringBuilder message = new StringBuilder("🔔 ").append(serviceTitle).append("\n\n")
                .append("ស្នើរដោយ: ").append(safe(request.getRequester().fullName()))
                .append("\nលេខឡាន: ").append(safe(request.getTruck().getLicensePlate()))
                .append("\nប្រភេទការថែទាំ: ").append(serviceLabel)
                .append("\nគីឡូដែលលើស: ").append(number(requestRemainingKm(request)))
                .append("\nឡានគ្រប់គ្រងដោយយានដ្ឋាន: ")
                .append(safe(resolveGroupLabel(request.getTruck().getGroupName())))
                .append("\nហេតុផល: ").append(safe(request.getReason()))
                .append("\nគីឡូស្នើរត្រូវរត់: ").append(number(request.getKmForNextDestination()))
                .append(" គីឡូម៉ែត្រ");
        if (request.getUpdatedBy() != null && request.getUpdatedAt() != null) {
            message.append("\nកែប្រែដោយ: ").append(safe(request.getUpdatedBy().fullName()))
                    .append("\nកែប្រែនៅ: ")
                    .append(request.getUpdatedAt().format(DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm:ss a")));
        }
        return message.toString();
    }

    private String approvalKeyboard(FatOilTelegramSetting setting, FatOilServiceRequest request) {
        String baseUrl = setting.getApplicationBaseUrl()
                + "/admin/trucks/fats-oils/request-pending-and-approve";
        return keyboard(List.of(
                Map.of("text", "✅ Approve", "url", baseUrl + "?openRequest=" + request.getId() + "&action=approve"),
                Map.of("text", "❌ Reject", "url", baseUrl + "?openRequest=" + request.getId() + "&action=reject")));
    }

    private String actionKeyboard(FatOilTelegramSetting setting, FatOilServiceRequest request,
            boolean pendingActions) {
        if (!setting.isAllowActionButtons()) {
            return null;
        }
        return pendingActions ? approvalKeyboard(setting, request) : viewKeyboard(setting, request);
    }

    private FatOilTelegramSetting activeSetting() {
        FatOilTelegramSetting setting = repository.findFirstByOrderByIdAsc().orElse(null);
        return setting != null && setting.isEnabled() && setting.getBotToken() != null
                && !setting.getBotToken().isBlank() && setting.getChatId() != null
                && !setting.getChatId().isBlank() && setting.getApplicationBaseUrl() != null
                && !setting.getApplicationBaseUrl().isBlank() ? setting : null;
    }

    private String requestSummary(FatOilServiceRequest request) {
        return "Truck: " + safe(request.getTruck().getLicensePlate()) + "\nService: "
                + safe(request.getType().getLabel());
    }

    private String safe(String value) {
        return html(value == null || value.isBlank() ? "—" : value);
    }

    private double requestRemainingKm(FatOilServiceRequest request) {
        Double value = request.getType() == timdev.timdev.enums.FatOilRequestType.FATS
                ? request.getTruck().getKmFatsBalance()
                : request.getTruck().getKmOilsBalance();
        return value == null ? 0 : value;
    }

    private String number(Double value) {
        if (value == null)
            return "0";
        return value == Math.rint(value) ? String.format(java.util.Locale.US, "%.0f", value)
                : String.format(java.util.Locale.US, "%.2f", value);
    }

    private String html(String value) {
        return value == null ? ""
                : value.replace("&", "&amp;").replace("<", "&lt;")
                        .replace(">", "&gt;").replace("\"", "&quot;");
    }

    private String viewKeyboard(FatOilTelegramSetting setting, FatOilServiceRequest request) {
        String url = setting.getApplicationBaseUrl() + "/admin/trucks/fats-oils/requested?openRequest="
                + request.getId() + "&action=view";
        return keyboard(List.of(Map.of("text", "👁 View request", "url", url)));
    }

    private String keyboard(List<Map<String, String>> buttons) {
        try {
            return objectMapper.writeValueAsString(Map.of("inline_keyboard", List.of(buttons)));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to build Telegram buttons.", exception);
        }
    }

    private void queueAfterCommit(FatOilTelegramSetting setting, String message, String replyMarkup,
            Long replyToMessageId, Long captureMessageForRequestId) {
        Runnable sender = () -> sendAsync(setting.getBotToken(), setting.getChatId(), message,
                replyMarkup, replyToMessageId, captureMessageForRequestId);
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sender.run();
                }
            });
        } else {
            sender.run();
        }
    }

    private void sendAsync(String token, String chatId, String message, String replyMarkup,
            Long replyToMessageId, Long captureMessageForRequestId) {
        try {
            StringBuilder body = new StringBuilder("chat_id=").append(encode(chatId))
                    .append("&text=").append(encode(message))
                    .append("&parse_mode=HTML");
            if (replyMarkup != null)
                body.append("&reply_markup=").append(encode(replyMarkup));
            if (replyToMessageId != null) {
                String replyParameters = objectMapper.writeValueAsString(Map.of("message_id", replyToMessageId));
                body.append("&reply_parameters=").append(encode(replyParameters));
            }
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.telegram.org/bot" + token + "/sendMessage"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
            httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenAccept(response -> {
                        if (response.statusCode() < 200 || response.statusCode() >= 300) {
                            log.warn("Telegram notification returned HTTP {}", response.statusCode());
                        } else if (captureMessageForRequestId != null) {
                            captureTelegramMessageId(captureMessageForRequestId, response.body());
                        }
                    }).exceptionally(error -> {
                        log.warn("Unable to send Telegram notification: {}", error.getMessage());
                        return null;
                    });
        } catch (Exception exception) {
            log.warn("Unable to prepare Telegram notification: {}", exception.getMessage());
        }
    }

    private void captureTelegramMessageId(Long requestId, String responseBody) {
        try {
            JsonNode messageId = objectMapper.readTree(responseBody).path("result").path("message_id");
            if (messageId.canConvertToLong()) {
                requestRepository.findById(requestId).ifPresent(request -> {
                    request.setTelegramMessageId(messageId.longValue());
                    requestRepository.save(request);
                });
            }
        } catch (Exception exception) {
            log.warn("Unable to store Telegram message ID: {}", exception.getMessage());
        }
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
