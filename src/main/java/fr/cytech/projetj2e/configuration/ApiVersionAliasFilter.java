package fr.cytech.projetj2e.configuration;

import java.io.IOException;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Version 1 de l'API REST : /api/v1/... répond exactement comme /api/... (sujet : CRUD REST de type /api/v1,
 * utilisable depuis Bruno ; collection dans bruno/). Le frontend React reste sur /api.
 *
 * Le filtre passe après Spring Security : session et jeton CSRF sont contrôlés sur la requête /api/v1 d'origine,
 * puis la requête est transmise (forward) au contrôleur /api correspondant. Aucune route n'est dupliquée.
 */
@Configuration
public class ApiVersionAliasFilter {

    public static final String VERSIONED_PREFIX = "/api/v1";
    public static final String API_PREFIX = "/api";

    /** Après la chaîne Spring Security (ordre -100 par défaut). */
    static final int ORDER = 0;

    @Bean
    FilterRegistrationBean<OncePerRequestFilter> apiVersionAlias() {
        FilterRegistrationBean<OncePerRequestFilter> registration = new FilterRegistrationBean<>(new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                String path = request.getRequestURI().substring(request.getContextPath().length());
                if (path.equals(VERSIONED_PREFIX) || path.startsWith(VERSIONED_PREFIX + "/")) {
                    String target = API_PREFIX + path.substring(VERSIONED_PREFIX.length());
                    request.getRequestDispatcher(target).forward(request, response);
                    return;
                }
                chain.doFilter(request, response);
            }
        });
        registration.addUrlPatterns(VERSIONED_PREFIX + "/*");
        registration.setOrder(ORDER);
        registration.setName("apiVersionAlias");
        return registration;
    }
}
