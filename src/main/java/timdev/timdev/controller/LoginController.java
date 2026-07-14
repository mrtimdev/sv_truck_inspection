package timdev.timdev.controller;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import timdev.timdev.service.PermissionRedirectService;

@Controller
public class LoginController {
    
    private final AuthenticationManager authenticationManager;
    private final PermissionRedirectService permissionRedirectService;

    public LoginController(AuthenticationManager authenticationManager,
                           PermissionRedirectService permissionRedirectService) {
        this.authenticationManager = authenticationManager;
        this.permissionRedirectService = permissionRedirectService;
    }
    @GetMapping("/auth/login")
    public String showLoginForm(
        Authentication authentication,
        @RequestParam(required = false) String error,
        @RequestParam(required = false) String logout,
        @RequestParam(required = false) String expired,
        Model model) {
        if (authentication != null && authentication.isAuthenticated()) {
            return "redirect:" + permissionRedirectService.resolveRedirectPath(authentication);
        }
        
        if ("permission".equals(error)) {
            model.addAttribute("error", "No module permission is assigned to this account.");
        } else if (error != null) {
            model.addAttribute("error", "Invalid username or password");
        }
        if (logout != null) {
            model.addAttribute("message", "You have been logged out successfully");
        } else if (expired != null) {
            model.addAttribute("message", "Your session was terminated. Please sign in again.");
        }
        return "auth/login";
    }

    

    @PostMapping("/auth/login")
    public String login(@RequestParam String username, 
                    @RequestParam String password,
                    HttpServletRequest request) {
        try {
            Authentication authentication = this.authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(username, password)
            );
            
            SecurityContextHolder.getContext().setAuthentication(authentication);
            
            return "redirect:" + permissionRedirectService.resolveRedirectPath(authentication);
        } catch (AuthenticationException e) {
            // Add error message and return to login page
            request.getSession().setAttribute("error", "Invalid username or password");
            return "redirect:/auth/login?error=true";
        }
    }

    // @PostMapping("/auth/logout")
    // public String logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
    //     if (authentication != null) {
    //         new SecurityContextLogoutHandler().logout(request, response, authentication);
    //     }
    //     // Redirect to login page after logout
    //     return "redirect:/auth/login?logout";
    // }

    @PostMapping("/auth/logout")
    public String logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        if (authentication != null) {
            new SecurityContextLogoutHandler().logout(request, response, authentication);
        }

        // Delete remember-me cookie
        Cookie cookie = new Cookie("remember-me", null);
        cookie.setPath("/");
        cookie.setHttpOnly(true);
        cookie.setMaxAge(0);
        response.addCookie(cookie);

        return "redirect:/auth/login?logout=true";
    }

}
