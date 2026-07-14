package timdev.timdev.controller;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import timdev.timdev.service.PermissionRedirectService;

@Controller
public class HomeController {

    private final PermissionRedirectService permissionRedirectService;

    public HomeController(PermissionRedirectService permissionRedirectService) {
        this.permissionRedirectService = permissionRedirectService;
    }
    
    @GetMapping("/")
    public String handleRootRequest(Authentication authentication) {
        if (authentication != null && authentication.isAuthenticated()) {
            return "redirect:" + permissionRedirectService.resolveRedirectPath(authentication);
        }
        return "redirect:/auth/login";
    }

    @GetMapping("/access-denied")
    public String accessDenied() {
        return "auth/access-denied";
    }

}
