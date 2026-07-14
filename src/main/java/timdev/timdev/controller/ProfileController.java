package timdev.timdev.controller;

import java.io.IOException;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.validation.Valid;
import timdev.timdev.dto.CustomUserDetails;
import timdev.timdev.dto.UserProfileForm;
import timdev.timdev.entity.User;
import timdev.timdev.service.AvatarStorageService;
import timdev.timdev.service.UserService;
import timdev.timdev.service.UserSessionService;

@Controller
public class ProfileController {

    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final UserSessionService userSessionService;
    private final AvatarStorageService avatarStorageService;

    public ProfileController(UserService userService,
                             PasswordEncoder passwordEncoder,
                             UserSessionService userSessionService,
                             AvatarStorageService avatarStorageService) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.userSessionService = userSessionService;
        this.avatarStorageService = avatarStorageService;
    }

    @GetMapping({"/me", "/admin/users/profile"})
    public String showProfile(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        User user = findCurrentUser(principal);
        model.addAttribute("profile", UserProfileForm.from(user));
        return "admin/users/profile";
    }

    @PostMapping({"/me", "/admin/users/profile", "/admin/users/profile/{ignoredId}"})
    public String updateProfile(
            @PathVariable(name = "ignoredId", required = false) Long ignoredId,
            @Valid @ModelAttribute("profile") UserProfileForm form,
            BindingResult result,
            @RequestParam(value = "avatarFile", required = false) MultipartFile avatarFile,
            @AuthenticationPrincipal CustomUserDetails principal,
            Model model,
            RedirectAttributes redirectAttributes) {

        User existingUser = findCurrentUser(principal);
        validateUniqueFields(form, existingUser, result);
        boolean passwordChanged = validatePasswordConfirmation(form, result);
        form.setAvatarPath(existingUser.getAvatarPath());

        if (result.hasErrors()) {
            return "admin/users/profile";
        }

        String newAvatarPath = null;
        try {
            newAvatarPath = avatarStorageService.store(avatarFile);
        } catch (IllegalArgumentException | IOException exception) {
            model.addAttribute("avatarError", exception.getMessage());
            return "admin/users/profile";
        }

        String oldUsername = existingUser.getUsername();
        String oldAvatarPath = existingUser.getAvatarPath();
        applyProfile(existingUser, form);
        if (passwordChanged) {
            existingUser.setPassword(passwordEncoder.encode(form.getPassword()));
        }
        if (newAvatarPath != null) {
            existingUser.setAvatarPath(newAvatarPath);
        }

        try {
            userService.updateUser(existingUser);
        } catch (RuntimeException exception) {
            avatarStorageService.delete(newAvatarPath);
            throw exception;
        }

        if (newAvatarPath != null) {
            avatarStorageService.delete(oldAvatarPath);
        }

        if (passwordChanged) {
            userSessionService.terminateUserSessions(oldUsername);
        }
        synchronizePrincipal(principal.getUser(), existingUser);

        redirectAttributes.addFlashAttribute("success", "Your profile was updated.");
        return "redirect:/me";
    }

    private User findCurrentUser(CustomUserDetails principal) {
        return userService.findById(principal.getUser().getId())
                .orElseThrow(() -> new IllegalArgumentException("Authenticated user no longer exists."));
    }

    private void validateUniqueFields(UserProfileForm form, User existingUser, BindingResult result) {
        if (!existingUser.getUsername().equals(form.getUsername())
                && userService.existsByUsername(form.getUsername())) {
            result.rejectValue("username", "duplicate", "Username already exists.");
        }
        if (!existingUser.getEmail().equals(form.getEmail())
                && userService.existsByEmail(form.getEmail())) {
            result.rejectValue("email", "duplicate", "Email already exists.");
        }
    }

    private boolean validatePasswordConfirmation(UserProfileForm form, BindingResult result) {
        boolean hasPassword = form.getPassword() != null && !form.getPassword().isBlank();
        boolean hasConfirmation = form.getPasswordConfirmation() != null
                && !form.getPasswordConfirmation().isBlank();
        if (!hasPassword && !hasConfirmation) {
            return false;
        }
        if (!hasPassword || !hasConfirmation || !form.getPassword().equals(form.getPasswordConfirmation())) {
            result.rejectValue("passwordConfirmation", "mismatch", "Passwords do not match.");
            return false;
        }
        return true;
    }

    private void applyProfile(User user, UserProfileForm form) {
        user.setFirstName(form.getFirstName());
        user.setLastName(form.getLastName());
        user.setUsername(form.getUsername());
        user.setEmail(form.getEmail());
        user.setPhoneNumber(form.getPhoneNumber());
    }

    private void synchronizePrincipal(User principalUser, User savedUser) {
        principalUser.setFirstName(savedUser.getFirstName());
        principalUser.setLastName(savedUser.getLastName());
        principalUser.setUsername(savedUser.getUsername());
        principalUser.setEmail(savedUser.getEmail());
        principalUser.setPhoneNumber(savedUser.getPhoneNumber());
        principalUser.setAvatarPath(savedUser.getAvatarPath());
    }
}
