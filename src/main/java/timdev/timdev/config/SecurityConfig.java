package timdev.timdev.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;

import timdev.timdev.enums.RoleType;
import timdev.timdev.service.CustomUserDetailsService;
import timdev.timdev.service.PermissionRedirectService;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

        private final JwtAuthenticationFilter jwtAuthenticationFilter;
        private final CustomUserDetailsService customUserDetailsService;
        private final PermissionRedirectService permissionRedirectService;

        public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                        CustomUserDetailsService customUserDetailsService,
                        PermissionRedirectService permissionRedirectService) {
                this.jwtAuthenticationFilter = jwtAuthenticationFilter;
                this.customUserDetailsService = customUserDetailsService;
                this.permissionRedirectService = permissionRedirectService;

        }

        @SuppressWarnings({ "removal", "deprecation" })
        @Bean
        public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
                http
                                // Split configuration for API and Web
                                .securityMatcher("/api/v1/**", "/**")
                                .authorizeHttpRequests(auth -> auth
                                                // Public endpoints
                                                .requestMatchers(
                                                                "/",
                                                                "/auth/login",
                                                                "/auth/register",
                                                                "/css/**",
                                                                "/js/**",
                                                                "/images/**",
                                                                "/webjars/**",
                                                                "/error",
                                                                "/access-denied")
                                                .permitAll()

                                                // The reminder feed validates its dedicated worker token.
                                                .requestMatchers("/api/v1/maintenance-reminders/due", "/api/v1/maintenance-reminders/drivers", "/api/v1/maintenance-reminders/attempt").permitAll()

                                                // API endpoints
                                                .requestMatchers("/api/v1/auth/**").permitAll()
                                                .requestMatchers("/api/v1/truck-statuses", "/api/v1/truck-statuses/**")
                                                .permitAll()
                                                .requestMatchers("/api/v1/all/truck-statuses",
                                                                "/api/v1/all/truck-statuses/**")
                                                .permitAll()
                                                .requestMatchers("/api/v1/statuses", "/api/v1/statuses/**").permitAll()
                                                .requestMatchers("/api/v1/**").authenticated()
                                                .requestMatchers("/api/v1/**")
                                                .hasAnyRole(
                                                                RoleType.USER.toString(),
                                                                RoleType.ADMIN.toString(),
                                                                RoleType.MANAGER.toString(),
                                                                RoleType.SUPERVISOR.toString(),
                                                                RoleType.REPAIRMAN.toString())

                                                // Web page permissions
                                                .requestMatchers("/admin/dashboard", "/dashboard/**")
                                                .hasAuthority("DASHBOARD_FATS_OILS")
                                                .requestMatchers("/admin/trucks/shoot/fats", "/admin/trucks/fats/shoot",
                                                                "/admin/trucks/status", "/admin/trucks/status/**")
                                                .hasAnyAuthority("TRUCK_FATS_SHOOT", "TRUCK_OILS_CHANGE", "TRUCKS_MANAGE")
                                                .requestMatchers("/admin/trucks/change/oils",
                                                                "/admin/trucks/oils/change")
                                                .hasAuthority("TRUCK_OILS_CHANGE")
                                                .requestMatchers("/admin/trucks/fat-oil/status-report",
                                                                "/admin/trucks/fat-oil/status-report/**")
                                                .hasAnyAuthority("FATS_REPORTS", "OILS_REPORTS")
                                                .requestMatchers("/admin/trucks/fat-oil/distance-status-report",
                                                                "/admin/trucks/fat-oil/distance-status-report/**")
                                                .hasAnyAuthority("FATS_REPORTS", "OILS_REPORTS")
                                                .requestMatchers("/admin/trucks/fats-status-report",
                                                                "/admin/trucks/fats-status-report/**")
                                                .hasAuthority("FATS_STATUS_REPORT")
                                                .requestMatchers("/admin/trucks/oils-status-report",
                                                                "/admin/trucks/oils-status-report/**")
                                                .hasAuthority("OILS_STATUS_REPORT")
                                                .requestMatchers("/admin/trucks/fats/reports",
                                                                "/admin/trucks/fats/reports/**")
                                                .hasAuthority("FATS_REPORTS")
                                                .requestMatchers("/admin/trucks/oils/reports",
                                                                "/admin/trucks/oils/reports/**")
                                                .hasAuthority("OILS_REPORTS")
                                                .requestMatchers("/truck-distances/**", "/truck-distances")
                                                .hasAuthority("TRUCK_DISTANCES")
                                                .requestMatchers("/admin/trucks/fats-oils/request-pending-and-approve",
                                                                "/admin/trucks/fats-oils/request-pending-and-approve/**")
                                                .hasAuthority("FAT_OIL_REQUEST_REPORT")
                                                .requestMatchers("/admin/trucks/fats-oils/requested",
                                                                "/admin/trucks/fats-oils/requested/**")
                                                .hasAnyAuthority("FAT_OIL_REQUESTED", "FAT_OIL_REQUEST_REPORT")
                                                .requestMatchers("/admin/trucks/fats-oils/monitoring",
                                                                "/admin/trucks/fats-oils/monitoring/**")
                                                .hasAuthority("FAT_OIL_MONITOR")
                                                .requestMatchers("/admin/trucks", "/admin/trucks/**")
                                                .hasAuthority("TRUCKS_MANAGE")
                                                .requestMatchers("/inspections", "/inspections/create",
                                                                "/inspections/import",
                                                                "/inspections/dashboard")
                                                .hasAuthority("INSPECTIONS_MANAGE")
                                                .requestMatchers("/admin/trucks-inspection",
                                                                "/admin/trucks-inspection/**")
                                                .hasAuthority("TRUCKS_FOR_INSPECTIONS")
                                                .requestMatchers("/inspection/models", "/inspection/models/**")
                                                .hasAuthority("TRUCKS_FOR_INSPECTIONS")
                                                .requestMatchers("/inspections/reports", "/inspections/reports/**")
                                                .hasAuthority("INSPECTIONS_REPORTS")
                                                .requestMatchers("/maintenance", "/maintenance/edit/**")
                                                .hasAuthority("PM_PLANNING")
                                                .requestMatchers("/maintenance/history", "/maintenance/history/**")
                                                .hasAuthority("PM_REPORT")
                                                .requestMatchers("/maintenance/bulk", "/maintenance/bulk/**")
                                                .hasAuthority("PM_BULK_CREATE")
                                                .requestMatchers("/maintenance/import", "/maintenance/import/**")
                                                .hasAuthority("PM_IMPORT")
                                                .requestMatchers("/maintenance/template", "/maintenance/template/**")
                                                .hasAuthority("PM_TEMPLATE")
                                                .requestMatchers("/requests/module-2", "/requests/module-2/dashboard")
                                                .hasAuthority("REQUEST_DASHBOARD")
                                                .requestMatchers("/requests/module-2/reports",
                                                                "/requests/module-2/reports/**")
                                                .hasAuthority("REQUEST_REPORTS")
                                                .requestMatchers("/requests/module-2/repair/list")
                                                .hasAnyAuthority("REQUEST_REPAIR", "REQUEST_REPAIR_MANAGE",
                                                                "REQUEST_EXPECTED_DATE")
                                                .requestMatchers("/requests/module-2/spare-part/list")
                                                .hasAnyAuthority("REQUEST_SPARE_PART", "REQUEST_SPARE_PART_MANAGE",
                                                                "REQUEST_EXPECTED_DATE")
                                                .requestMatchers("/requests/module-2/repair/create",
                                                                "/requests/module-2/repair/edit/**",
                                                                "/requests/module-2/repair/delete/**")
                                                .hasAuthority("REQUEST_REPAIR_MANAGE")
                                                .requestMatchers("/requests/module-2/spare-part/create",
                                                                "/requests/module-2/spare-part/edit/**",
                                                                "/requests/module-2/spare-part/delete/**")
                                                .hasAuthority("REQUEST_SPARE_PART_MANAGE")
                                                .requestMatchers("/requests/module-2/repair/**")
                                                .hasAnyAuthority("REQUEST_REPAIR", "REQUEST_REPAIR_MANAGE")
                                                .requestMatchers("/requests/module-2/spare-part/**")
                                                .hasAnyAuthority("REQUEST_SPARE_PART", "REQUEST_SPARE_PART_MANAGE")
                                                .requestMatchers("/requests/module-2/*/expected-date")
                                                .hasAuthority("REQUEST_EXPECTED_DATE")
                                                .requestMatchers("/requests/module-2/settings/**")
                                                .hasAuthority("REQUEST_SETTINGS")
                                                .requestMatchers("/me", "/me/**", "/admin/users/profile",
                                                                "/admin/users/profile/**")
                                                .authenticated()
                                                .requestMatchers("/admin/users", "/admin/users/**")
                                                .hasAuthority("USERS_MANAGE")
                                                .requestMatchers("/fats-oils-settings", "/fats-oils-settings/**")
                                                .hasAuthority("SETTINGS_MANAGE")
                                                .requestMatchers("/admin/drivers", "/admin/drivers/**").hasAuthority("USERS_MANAGE")
                                                .requestMatchers("/settings/maintenance-reminders", "/settings/maintenance-reminders/history", "/settings/maintenance-reminders/history/**", "/settings/maintenance-reminders/monitor", "/settings/maintenance-reminders/driver-profile", "/settings/maintenance-reminders/preferred-phone", "/settings/maintenance-reminders/queue-control", "/settings/maintenance-reminders/queue-progress", "/settings/fats-oils-telegram",
                                                                "/settings/fats-oils-telegram/**")
                                                .hasAuthority("SETTINGS_MANAGE")

                                                // Web endpoints
                                                .requestMatchers("/**")
                                                .hasAnyRole(
                                                                RoleType.USER.toString(),
                                                                RoleType.ADMIN.toString(),
                                                                RoleType.MANAGER.toString(),
                                                                RoleType.SUPERVISOR.toString(),
                                                                RoleType.REPAIRMAN.toString())

                                                .anyRequest().authenticated())

                                // Form login configuration for Thymeleaf
                                .formLogin(form -> form
                                                .loginPage("/auth/login")
                                                .loginProcessingUrl("/auth/login")
                                                .successHandler((request, response, authentication) -> response
                                                                .sendRedirect(permissionRedirectService
                                                                                .resolveRedirectPath(authentication)))
                                                .failureUrl("/auth/login?error=true")
                                                .permitAll())
                                .exceptionHandling(exception -> exception
                                                .accessDeniedHandler((request, response, accessDeniedException) -> {
                                                        var authentication = org.springframework.security.core.context.SecurityContextHolder
                                                                        .getContext()
                                                                        .getAuthentication();
                                                        response.sendRedirect(permissionRedirectService
                                                                        .resolveRedirectPath(authentication));
                                                }))

                                // Logout configuration
                                .logout(logout -> logout
                                                .logoutRequestMatcher(new AntPathRequestMatcher("/auth/logout"))
                                                .logoutSuccessUrl("/auth/login?logout=true")
                                                .invalidateHttpSession(true)
                                                .deleteCookies("JSESSIONID", "remember-me")
                                                .permitAll())

                                // Keep all web sessions in the registry so authorized administrators can
                                // inspect and terminate an individual session or every session for a user.
                                .sessionManagement(session -> session
                                                .maximumSessions(-1)
                                                .sessionRegistry(sessionRegistry())
                                                .expiredSessionStrategy(event -> {
                                                        CookieUtils.deleteCookie(event.getResponse(), "JSESSIONID");
                                                        CookieUtils.deleteCookie(event.getResponse(), "remember-me");
                                                        event.getResponse().sendRedirect(
                                                                        event.getRequest().getContextPath()
                                                                                        + "/auth/login?expired=true");
                                                }))

                                .rememberMe(rememberMe -> rememberMe
                                                .key("uniqueAndSecretKey") // use a strong secret key
                                                .tokenValiditySeconds(Integer.MAX_VALUE)
                                                .rememberMeParameter("remember-me") // name of checkbox in login form
                                                .userDetailsService(customUserDetailsService))

                                // API specific configurations
                                .csrf(csrf -> csrf
                                                .ignoringRequestMatchers("/api/v1/**") // Disable CSRF for API
                                )

                                // Add JWT filter for API requests
                                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

                return http.build();
        }

        @SuppressWarnings("deprecation")
        @Bean
        public AuthenticationProvider authenticationProvider() {
                DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
                authProvider.setUserDetailsService(customUserDetailsService);
                authProvider.setPasswordEncoder(passwordEncoder());
                return authProvider;
        }

        @Bean
        public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
                return authConfig.getAuthenticationManager();
        }

        @Bean
        public PasswordEncoder passwordEncoder() {
                return new BCryptPasswordEncoder();
        }

        @Bean
        public SessionRegistry sessionRegistry() {
                return new SessionRegistryImpl();
        }

        @Bean
        public static HttpSessionEventPublisher httpSessionEventPublisher() {
                return new HttpSessionEventPublisher();
        }
}
