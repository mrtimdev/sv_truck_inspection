package timdev.timdev.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import jakarta.validation.Valid;
import timdev.timdev.entity.User;
import timdev.timdev.enums.PermissionType;
import timdev.timdev.enums.RoleType;
import timdev.timdev.service.UserService;
import timdev.timdev.service.UserSessionService;

@Controller
@RequestMapping("/admin/users")
// @PreAuthorize("hasRole('ADMIN')")
public class UserController {
    
    @Autowired
    private UserService userService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserSessionService userSessionService;

    private void addUserFormAttributes(Model model) {
        model.addAttribute("roleTypes", List.of(RoleType.USER, RoleType.ADMIN));
        model.addAttribute("permissionTypes", PermissionType.values());
    }
    
    @GetMapping
    public String listUsers(Model model) {
        List<User> users = userService.getUsersNotInRoles(List.of(RoleType.REPAIRMAN));
        model.addAttribute("users", users);
        addUserFormAttributes(model);
        return "admin/users/list";
    }
    
    @GetMapping("/create")
    public String showCreateForm(Model model) {
        model.addAttribute("user", new User());
        addUserFormAttributes(model);
        return "admin/users/form";
    }
    
    @PostMapping("/create")
    public String createUser(@Valid @ModelAttribute("user") User user, 
                           BindingResult result, Model model) {
        if (result.hasErrors()) {
            addUserFormAttributes(model);
            return "admin/users/form";
        }
    
        if (userService.existsByUsername(user.getUsername())) {
            model.addAttribute("usernameError", "Username already exists");
            addUserFormAttributes(model);
            return "admin/users/form";
        }
        
        if (userService.existsByEmail(user.getEmail())) {
            model.addAttribute("emailError", "Email already exists");
            addUserFormAttributes(model);
            return "admin/users/form";
        }
        
        userService.saveUser(user);
        return "redirect:/admin/users?success=created";
    }

    @GetMapping("/edit/{id}")
    public String showEditForm(@PathVariable Long id, Model model) {
        User user = userService.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid user ID: " + id));

        // Never bind the stored password hash back into the edit form. A blank value
        // means "keep the current password"; a non-blank value is a real change.
        user.setPassword(null);
        model.addAttribute("user", user);
        addUserFormAttributes(model);
        return "admin/users/form";
    }

    @PostMapping("/edit/{id}")
    public String updateUser(@PathVariable Long id, 
                           @Valid @ModelAttribute("user") User userDetails,
                           BindingResult result, Model model) {
        if (result.hasErrors()) {
            addUserFormAttributes(model);
            return "admin/users/form";
        }
        
        User existingUser = userService.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid user ID: " + id));
        String existingUsername = existingUser.getUsername();
        
        // Check if username is changed and already exists
        if (!existingUser.getUsername().equals(userDetails.getUsername()) && 
            userService.existsByUsername(userDetails.getUsername())) {
            model.addAttribute("usernameError", "Username already exists");
            addUserFormAttributes(model);
            return "admin/users/form";
        }
        
        // Check if email is changed and already exists
        if (!existingUser.getEmail().equals(userDetails.getEmail()) && 
            userService.existsByEmail(userDetails.getEmail())) {
            model.addAttribute("emailError", "Email already exists");
            addUserFormAttributes(model);
            return "admin/users/form";
        }
        
        // Update user details
        existingUser.setFirstName(userDetails.getFirstName());
        existingUser.setLastName(userDetails.getLastName());
        existingUser.setEmail(userDetails.getEmail());
        existingUser.setUsername(userDetails.getUsername());
        existingUser.setPhoneNumber(userDetails.getPhoneNumber());
        existingUser.setActive(userDetails.isActive());
        
        existingUser.setRole(userDetails.getRole());
        existingUser.setPermissions(userDetails.getPermissions());
        
        // Only update password if it's not empty
        boolean passwordChanged = hasNewPassword(userDetails);
        if (passwordChanged) {
            existingUser.setPassword(passwordEncoder.encode(userDetails.getPassword()));
        }
        
        userService.updateUser(existingUser);
        if (passwordChanged) {
            userSessionService.terminateUserSessions(existingUsername);
        }
        return "redirect:/admin/users?success=updated";
    }

    static boolean hasNewPassword(User user) {
        return user.getPassword() != null && !user.getPassword().isBlank();
    }
    
    @PostMapping("/toggle-status/{id}")
    public String toggleUserStatus(@PathVariable Long id) {
        User user = userService.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid user ID: " + id));
        
        user.setActive(!user.isActive());
        userService.updateUser(user);
        
        return "redirect:/admin/users?success=status_updated";
    }
}
