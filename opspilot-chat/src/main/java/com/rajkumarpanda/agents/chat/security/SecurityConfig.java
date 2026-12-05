package com.rajkumarpanda.agents.chat.security;

import static org.springframework.security.config.Customizer.withDefaults;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authorization.AuthorizationEventPublisher;
import org.springframework.security.authorization.SpringAuthorizationEventPublisher;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Who may call what. Customers sign in and see only their own data; staff
 * and admin endpoints need a role. Browsers get CSRF protection; scripts
 * that send their credentials in a header do not need it.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(DemoUsers.class)
public class SecurityConfig {

    private static final Logger log =
            LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/staff/**", "/api/inbox")
                        .hasRole("STAFF")
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // Chapter 22: the load balancer asks, unsigned.
                        .requestMatchers("/actuator/health",
                                "/actuator/health/liveness",
                                "/actuator/health/readiness").permitAll()
                        .requestMatchers("/actuator/**").hasRole("ADMIN")
                        .requestMatchers("/api/**", "/chat.html")
                        .authenticated()
                        .anyRequest().permitAll())
                .formLogin(withDefaults())
                .httpBasic(withDefaults())
                // A CSRF attack rides on the browser's session cookie. A
                // request that carries its own Authorization header cannot.
                .csrf(csrf -> csrf.spa().ignoringRequestMatchers(
                        request -> request.getHeader("Authorization") != null))
                .build();
    }

    /**
     * Demo users only: the three seeded customers, a staff member and an
     * admin, all with one password from OPSPILOT_DEMO_PASSWORD. Without it,
     * nobody can sign in. In production, use your identity provider.
     */
    @Bean
    InMemoryUserDetailsManager users(DemoUsers demo) {
        PasswordEncoder encoder =
                PasswordEncoderFactories.createDelegatingPasswordEncoder();
        List<UserDetails> users = new ArrayList<>();
        if (demo.password() == null || demo.password().isBlank()) {
            log.warn("OPSPILOT_DEMO_PASSWORD is not set: no demo users");
            return new InMemoryUserDetailsManager(users);
        }
        String hash = encoder.encode(demo.password());
        demo.customers().forEach(email -> users.add(User.withUsername(email)
                .password(hash).roles("CUSTOMER").build()));
        users.add(User.withUsername(demo.staff()).password(hash)
                .roles("STAFF").build());
        users.add(User.withUsername(demo.admin()).password(hash)
                .roles("STAFF", "ADMIN").build());
        return new InMemoryUserDetailsManager(users);
    }

    /** Without this bean, Spring Security publishes no denied events. */
    @Bean
    AuthorizationEventPublisher authorizationEvents(
            ApplicationEventPublisher publisher) {
        return new SpringAuthorizationEventPublisher(publisher);
    }

    @Bean
    WebMvcConfigurer customerIdParameters(CustomerDirectory customers) {
        CustomerIdResolver resolver = new CustomerIdResolver(customers);
        return new WebMvcConfigurer() {
            @Override
            public void addArgumentResolvers(
                    List<HandlerMethodArgumentResolver> resolvers) {
                resolvers.add(resolver);
            }
        };
    }
}
