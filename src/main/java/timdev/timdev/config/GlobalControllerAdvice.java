package timdev.timdev.config;

import java.util.Locale;
import java.util.Map;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import org.springframework.web.util.UriComponentsBuilder;

import jakarta.servlet.http.HttpServletRequest;
import timdev.timdev.dto.CustomUserDetails;

@ControllerAdvice
public class GlobalControllerAdvice {
    
    @ModelAttribute("currentUser")
    public UserDetails getCurrentUser(@AuthenticationPrincipal CustomUserDetails userDetails) {
        return userDetails;
    }

    @ModelAttribute("requestURI")
    public String addRequestURI(HttpServletRequest request) {
        return request.getRequestURI();
    }

    @ModelAttribute("languageLinks")
    public Map<String, String> languageLinks(HttpServletRequest request) {
        var query = UriComponentsBuilder.newInstance().query(request.getQueryString());
        return Map.of("en", languageQuery(query, "en"), "km", languageQuery(query, "km"));
    }

    private String languageQuery(UriComponentsBuilder query, String language) {
        return "?" + query.replaceQueryParam("lang", language).build().getQuery();
    }

    @ModelAttribute("currentLang")
    public String addCurrentLang(Locale locale) {
        String localeString = locale.getLanguage();
        return localeString;
    }

}
