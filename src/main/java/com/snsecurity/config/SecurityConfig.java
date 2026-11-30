package com.snsecurity.config;

import java.io.IOException;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

import com.snsecurity.model.Role;
import com.snsecurity.service.AdminUserDetailsService;
import com.snsecurity.service.CitoyenService;
import com.snsecurity.service.CitoyenUserDetailsService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// Deux chaines de filtres, une par population, chacune avec sa page de
// connexion, sa source de comptes et SA PROPRE SESSION D'AUTHENTIFICATION :
// 1. Espace public et citoyen : /, /signaler/**, /suivi/**, /inscription,
//    /connexion, /deconnexion, /citoyen/**. Comptes Citoyen (ROLE_CITOYEN).
//    Deposer un signalement exige d'etre connecte (redirection vers /connexion).
// 2. Tout le reste : back-office (SUPER_ADMIN, ADMIN, AGENT), connexion /admin/login.
//
// Sessions separees : chaque chaine range son contexte de securite sous une
// cle differente de la session HTTP. Un agent connecte au back-office n'est
// donc pas connecte cote citoyen (et inversement), et se deconnecter d'un
// espace ne deconnecte pas l'autre.
//
// Protections communes aux deux chaines :
// - CSRF actif partout (jamais desactive) : chaque formulaire Thymeleaf
//   construit avec th:action recoit le jeton automatiquement ;
// - mots de passe hashes en BCrypt ;
// - identifiant de session regenere a la connexion (anti fixation de session) ;
// - limitation des tentatives de connexion (LimiteurTentativesConnexion) ;
// - en-tetes X-Frame-Options: DENY, Content-Security-Policy, Referrer-Policy.
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    // Cle de session du contexte citoyen (le back-office garde la cle par
    // defaut de Spring Security, SPRING_SECURITY_CONTEXT).
    public static final String CLE_SESSION_CITOYEN = "SN_SECURITY_CONTEXTE_CITOYEN";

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

    // Depot du contexte citoyen : sans etat (seule la cle compte), on peut
    // donc en creer une instance partout ou il faut lire ou ecrire ce contexte
    // (CitoyenController apres un changement de telephone ou une suppression).
    public static HttpSessionSecurityContextRepository depotContexteCitoyen() {
        HttpSessionSecurityContextRepository depot = new HttpSessionSecurityContextRepository();
        depot.setSpringSecurityContextKey(CLE_SESSION_CITOYEN);
        return depot;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @Order(1)
    public SecurityFilterChain chaineCitoyen(HttpSecurity http, CitoyenUserDetailsService citoyens,
                                             PasswordEncoder passwordEncoder,
                                             LimiteurTentativesConnexion limiteur) throws Exception {
        HttpSessionSecurityContextRepository depot = depotContexteCitoyen();
        http
            .securityMatcher("/", "/signaler", "/signaler/**", "/suivi", "/suivi/**",
                    "/inscription", "/connexion", "/deconnexion", "/citoyen/**")
            .securityContext(contexte -> contexte.securityContextRepository(depot))
            .authenticationProvider(new FournisseurAuthentificationLimite(
                    fournisseur(citoyens, passwordEncoder), limiteur, "citoyen",
                    identifiant -> identifiant.contains("@") ? identifiant
                            : CitoyenService.normaliserTelephone(identifiant)))
            .authorizeHttpRequests(auth -> auth
                // Accueil, suivi par code (lecture seule, y compris pour les
                // anciens signalements deposes sans compte), inscription, connexion.
                .requestMatchers("/", "/suivi", "/suivi/**", "/inscription", "/connexion",
                        "/citoyen/inscription", "/citoyen/connexion").permitAll()
                // Deposer un signalement et l'espace citoyen : compte obligatoire.
                .requestMatchers("/signaler", "/signaler/**", "/citoyen/**").hasRole("CITOYEN")
                .anyRequest().permitAll()
            )
            .formLogin(form -> form
                .loginPage("/connexion")
                .loginProcessingUrl("/connexion")
                .usernameParameter("identifiant")
                .passwordParameter("motDePasse")
                // Retour a la page demandee (ex : /signaler), sinon "Mes signalements"
                .defaultSuccessUrl("/citoyen/mes-signalements")
                .failureHandler(echecConnexion("/connexion?erreur", "/connexion?bloque"))
                .permitAll()
            )
            .logout(logout -> logout
                .logoutUrl("/deconnexion")
                // La session HTTP est conservee : seul le contexte citoyen est
                // vide, une session back-office ouverte en parallele reste active.
                .invalidateHttpSession(false)
                .addLogoutHandler((requete, reponse, authentification) ->
                        depot.saveContext(SecurityContextHolder.createEmptyContext(), requete, reponse))
                .logoutSuccessUrl("/connexion?deconnecte")
                .permitAll()
            );
        protectionsCommunes(http);
        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain chaineBackOffice(HttpSecurity http, AdminUserDetailsService comptes,
                                                PasswordEncoder passwordEncoder,
                                                LimiteurTentativesConnexion limiteur) throws Exception {
        HttpSessionSecurityContextRepository depot = new HttpSessionSecurityContextRepository();
        http
            .securityContext(contexte -> contexte.securityContextRepository(depot))
            .authenticationProvider(new FournisseurAuthentificationLimite(
                    fournisseur(comptes, passwordEncoder), limiteur, "back-office", identifiant -> identifiant))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                        "/css/**", "/js/**", "/images/**", "/webjars/**", "/manifest.json",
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
                .failureHandler(echecConnexion("/admin/login?error", "/admin/login?bloque"))
                .permitAll()
            )
            .logout(logout -> logout
                .logoutUrl("/admin/logout")
                .invalidateHttpSession(false)
                .addLogoutHandler((requete, reponse, authentification) ->
                        depot.saveContext(SecurityContextHolder.createEmptyContext(), requete, reponse))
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
    private AuthenticationProvider fournisseur(UserDetailsService source, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider fournisseur = new DaoAuthenticationProvider();
        fournisseur.setUserDetailsService(source);
        fournisseur.setPasswordEncoder(passwordEncoder);
        return fournisseur;
    }

    // Identifiants incorrects -> urlErreur ; identifiant bloque apres trop
    // d'echecs -> urlBloque (message dedie sur la page de connexion).
    private AuthenticationFailureHandler echecConnexion(String urlErreur, String urlBloque) {
        return (requete, reponse, exception) -> rediriger(requete, reponse,
                exception instanceof LockedException ? urlBloque : urlErreur);
    }

    private static void rediriger(HttpServletRequest requete, HttpServletResponse reponse, String url)
            throws IOException {
        reponse.sendRedirect(requete.getContextPath() + url);
    }

    // Apres connexion au back-office : le super-administrateur arrive sur son
    // espace, les admins et agents sur le tableau de bord de leur commune.
    private SimpleUrlAuthenticationSuccessHandler redirectionSelonRole() {
        return new SimpleUrlAuthenticationSuccessHandler() {
            @Override
            protected String determineTargetUrl(HttpServletRequest request, HttpServletResponse response,
                                                Authentication authentication) {
                boolean superAdmin = authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .anyMatch(Role.SUPER_ADMIN.getAuthority()::equals);
                return superAdmin ? "/super-admin" : "/admin/dashboard";
            }
        };
    }
}
