package timdev.timdev.config;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;

final class CookieUtils {

    private CookieUtils() {
    }

    static void deleteCookie(HttpServletResponse response, String name) {
        Cookie cookie = new Cookie(name, "");
        cookie.setPath("/");
        cookie.setHttpOnly(true);
        cookie.setMaxAge(0);
        response.addCookie(cookie);
    }
}
