package timdev.timdev.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletRequest;
import timdev.timdev.service.UserSessionService;

@Controller
@RequestMapping("/admin/users/sessions")
public class UserSessionController {

    private final UserSessionService userSessionService;

    public UserSessionController(UserSessionService userSessionService) {
        this.userSessionService = userSessionService;
    }

    @GetMapping
    public String listSessions(HttpServletRequest request, Model model) {
        String currentSessionId = request.getSession(false) == null
                ? null
                : request.getSession(false).getId();
        model.addAttribute("sessions", userSessionService.getActiveSessions(currentSessionId));
        return "admin/users/sessions";
    }

    @PostMapping("/terminate")
    public String terminateSession(@RequestParam String sessionId, RedirectAttributes redirectAttributes) {
        if (userSessionService.terminateSession(sessionId)) {
            redirectAttributes.addFlashAttribute("success", "The session was terminated.");
        } else {
            redirectAttributes.addFlashAttribute("error", "The session is no longer active.");
        }
        return "redirect:/admin/users/sessions";
    }

    @PostMapping("/terminate-user")
    public String terminateUserSessions(@RequestParam String username, RedirectAttributes redirectAttributes) {
        int count = userSessionService.terminateUserSessions(username);
        if (count > 0) {
            redirectAttributes.addFlashAttribute("success",
                    count + " session" + (count == 1 ? " was" : "s were") + " terminated for " + username + ".");
        } else {
            redirectAttributes.addFlashAttribute("error", "No active sessions were found for " + username + ".");
        }
        return "redirect:/admin/users/sessions";
    }
}
