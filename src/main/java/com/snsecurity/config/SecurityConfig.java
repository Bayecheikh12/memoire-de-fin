package com.snsecurity.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

import com.snsecurity.model.Role;
import com.snsecurity.service.AdminUserDetailsService;
import com.snsecurity.service.CitoyenUserDetailsService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// Deux chaines de filtres, une par population, chacune avec sa page de
// connexion et sa source de comptes :
// 1. /citoyen/**     : comptes Citoyen (ROLE_CITOYEN), connexion /citoyen/connexion
// 2. tout le reste   : back-office (SUPER_ADMIN, ADMIN, AGENT), connexion /admin/login
// Le contexte de securite est stocke dans la meme session HTTP : un citoyen
// connecte est reconnu sur /signaler, mais n'obtient jamais un role du back-office.
//
// Protections communes aux deux chaines :
// - CSRF actif partout (jamais desactive) : chaque formulaire Thymeleaf
//   construit avec th:action recoit le jeton automatiquement ;
// - mots de passe hashes en BCrypt ;
// - identifiant de session regenere a la connexion (anti fixation de session) ;
// - en-tetes X-Frame-Options: DENY, Content-Security-Policy, Referrer-Policy.
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    // Sources autorisees : le site lui-meme et les CDN deja utilises par les
    // templates (Tabler/Bootstrap, Bootstrap Icons, Leaflet, Chart.js, police).
    // Aucun script inline n'est autorise : les scripts sont dans /js/.
    // 'unsafe-inline' reste necessaire pour les styles (attributs style="..."
    // des templates et styles poses par Leaflet), pas pour les scripts.
    static final String CONTENT_SECURITY_POLICY = String.join("; ",
            "default-src 'self'",
            "script-src 'self' https://cdn.jsdelivr.net https://unpkg.com",
            "style-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net https://unpkg.com https://fonts.googleapis.com",
            "font-src 'self' data: https://fonts.gstatic.com https://cdn.jsdelivr.net",
            "img-src 'self' data: blob: https://*.tile.openstreetmap.org https://unpkg.com",
            "connect-src 'self'",
            "object-src 'none'",
            "base-uri 'self'",
            "form-action 'self'",
            "frame-ancestors 'none'");

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @Order(1)
    public SecurityFilterChain chaineCitoyen(HttpSecurity http, CitoyenUserDetailsService citoyens,
                                             PasswordEncoder passwordEncoder) throws Exception {
        http
            .securityMatcher("/citoyen/**")
            .authenticationProvider(fournisseur(citoyens, passwordEncoder))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/citoyen/inscription", "/citoyen/connexion").permitAll()
                .anyRequest().hasRole("CITOYEN")
            )
            .formLogin(form -> form
                .loginPage("/citoyen/connexion")
                .loginProcessingUrl("/citoyen/connexion")
                .usernameParameter("identifiant")
                .passwordParameter("motDePasse")
                .defaultSuccessUrl("/citoyen/mes-signalements")
                .failureUrl("/citoyen/connexion?erreur")
                .permitAll()
            )
            .logout(logout -> logout
                .logoutUrl("/citoyen/deconnexion")
                .logoutSuccessUrl("/citoyen/connexion?deconnecte")
                .permitAll()
            );
        protectionsCommunes(http);
        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain chaineBackOffice(HttpSecurity http, AdminUserDetailsService comptes,
                                                PasswordEncoder passwordEncoder) throws Exception {
        http
            .authenticationProvider(fournisseur(comptes, passwordEncoder))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                        "/", "/signaler", "/signaler/**", "/suivi", "/suivi/**",
                        "/css/**", "/js/**", "/images/**", "/webjars/**",
                        "/admin/login", "/acces-refuse", "/error"
                ).permitAll()
                // Super-administrateur : communes, administrateurs de commune,
                // statistiques toutes communes.
                .requestMatchers("/super-admin/**").hasRole("SUPER_ADMIN")
                // Administration d'une commune : comptes, categories, synthese,
                // et assignation d'un signalement a un autre agent.
                .requestMatchers("/admin/utilisateurs/**", "/admin/categories/**", "/admin/synthese/**",
                        "/admin/signalements/*/assigner").hasRole("ADMIN")
                .requestMatchers("/agent/**").hasRole("AGENT")
                // /uploads/** porte les preuves jointes (potentiellement des
                // donnees personnelles) : reserve au back-office d'une commune.
                // Le filtrage fin (commune, categories) est fait par
                // PieceJointeController et les services via le Perimetre.
                .requestMatchers("/uploads/**", "/admin/**").hasAnyRole("ADMIN", "AGENT")
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/admin/login")
                .loginProcessingUrl("/admin/login")
                .successHandler(redirectionSelonRole())
                .failureUrl("/admin/login?error")
                .permitAll()
            )
            .logout(logout -> logout
                .logoutUrl("/admin/logout")
                .logoutSuccessUrl("/admin/login?logout")
                .permitAll()
            );
        protectionsCommunes(http);
        return http.build();
    }

    private void protectionsCommunes(HttpSecurity http) throws Exception {
        http
            // Nouvel identifiant de session a chaque connexion : un identifiant
            // pose avant l'authentification (fixation) devient inutilisable.
            .sessionManagement(session -> session
                .sessionFixation(fixation -> fixation.changeSessionId())
            )
            .headers(headers -> headers
                .frameOptions(frame -> frame.deny())
                .contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY))
                .referrerPolicy(referrer -> referrer
                    .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
            )
            .exceptionHandling(exceptions -> exceptions
                .accessDeniedPage("/acces-refuse")
            );
        // Pas de .csrf(disable) : la protection CSRF par defaut de Spring
        // Security reste active sur toutes les routes POST/PUT/DELETE.
    }

    // Fournisseur propre a chaque chaine (deux sources de comptes) : on ne
    // s'appuie pas sur la detection automatique d'un UserDetailsService unique.
    private DaoAuthenticationProvider fournisseur(UserDetailsService source, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider fournisseur = new DaoAuthenticationProvider();
        fournisseur.setUserDetailsService(source);
        fournisseur.setPasswordEncoder(passwordEncoder);
        return fournisseur;
    }

    // Apres connexion au back-office : le super-administrateur arrive sur son
    // espace, les admins et agents sur le tableau de bord de leur commune.
    private SimpleUrlAuthenticationSuccessHandler redirectionSelonRole() {
        SimpleUrlAuthenticationSuccessHandler handler = new SimpleUrlAuthenticationSuccessHandler() {
            @Override
            protected String determineTargetUrl(HttpServletRequest request, HttpServletResponse response,
                                                Authentication authentication) {
                boolean superAdmin = authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .anyMatch(Role.SUPER_ADMIN.getAuthority()::equals);
                return superAdmin ? "/super-admin" : "/admin/dashboard";
            }
        };
        return handler;
    }
}
