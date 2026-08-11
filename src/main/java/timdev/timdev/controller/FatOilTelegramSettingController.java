package timdev.timdev.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import timdev.timdev.entity.FatOilTelegramSetting;
import timdev.timdev.service.FatOilTelegramNotificationService;

@Controller
public class FatOilTelegramSettingController {

    private final FatOilTelegramNotificationService notificationService;

    public FatOilTelegramSettingController(FatOilTelegramNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping("/settings/fats-oils-telegram")
    public String index(Model model) {
        FatOilTelegramSetting setting = notificationService.getSetting();
        model.addAttribute("setting", setting);
        model.addAttribute("hasToken", setting.getBotToken() != null && !setting.getBotToken().isBlank());
        return "admin/fats_oils_telegram_settings";
    }

    @PostMapping("/settings/fats-oils-telegram")
    public String update(
            @RequestParam(defaultValue = "false") boolean enabled,
            @RequestParam(required = false) String botToken,
            @RequestParam(required = false) String chatId,
            @RequestParam(required = false) String applicationBaseUrl,
            @RequestParam(defaultValue = "false") boolean notifyRequested,
            @RequestParam(defaultValue = "false") boolean notifyApproved,
            @RequestParam(defaultValue = "false") boolean notifyRejected,
            @RequestParam(defaultValue = "false") boolean allowActionButtons,
            RedirectAttributes redirectAttributes) {
        try {
            notificationService.save(enabled, botToken, chatId, applicationBaseUrl,
                    notifyRequested, notifyApproved, notifyRejected, allowActionButtons);
            redirectAttributes.addFlashAttribute("success", "Telegram notification settings saved.");
        } catch (IllegalArgumentException exception) {
            redirectAttributes.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/settings/fats-oils-telegram";
    }
}
