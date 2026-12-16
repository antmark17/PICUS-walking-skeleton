
package it.picus.identity.infrastructure;

import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.OperatorDirectory;
import it.picus.identity.infrastructure.persistence.OptAccountService;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

        @Bean
        public PasswordEncoder passwordEncoder() {
                return new BCryptPasswordEncoder();
        }

        @Bean
        public SecurityFilterChain securityFilterChain(
                        HttpSecurity http,
                        RoleBasedAuthenticationSuccessHandler successHandler,
                        OperatorDirectory operatorDirectory,
                        OperatorAccountService operatorAccounts,
                        OptAccountService optAccounts) throws Exception {

                return http

                                .addFilterBefore(
                                                new OptSessionValidationFilter(
                                                                optAccounts),
                                                AuthorizationFilter.class)

                                .addFilterBefore(
                                                new OperatorSessionValidationFilter(
                                                                operatorDirectory,
                                                                operatorAccounts),
                                                AuthorizationFilter.class)

                                .authorizeHttpRequests(auth -> auth
                                                .requestMatchers(
                                                                "/login",
                                                                "/error",
                                                                "/css/**",
                                                                "/js/**",
                                                                "/images/**",
                                                                "/assets/**",
                                                                "/notifications/verify")
                                                .permitAll()

                                                .requestMatchers("/opt/**")
                                                .hasRole("OPT")

                                                .requestMatchers("/banco/**")
                                                .hasRole("BANCO")

                                                .requestMatchers("/operator/**")
                                                .hasRole("OPERATORE")

                                                .anyRequest().authenticated())

                                .csrf(Customizer.withDefaults())

                                .formLogin(form -> form
                                                .loginPage("/login")
                                                .loginProcessingUrl("/login")
                                                .successHandler(successHandler)
                                                .failureUrl("/login?error")
                                                .permitAll())

                                .logout(logout -> logout
                                                .logoutUrl("/logout")
                                                .logoutSuccessUrl("/login?logout")
                                                .invalidateHttpSession(true)
                                                .clearAuthentication(true)
                                                .deleteCookies("JSESSIONID"))

                                .build();
        }
}
