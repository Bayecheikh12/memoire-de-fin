package com.snsecurity.config;

import java.util.Locale;
import java.util.function.UnaryOperator;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;

// Enveloppe un fournisseur d'authentification (citoyens ou back-office) pour
// appliquer LimiteurTentativesConnexion : un identifiant bloque est refuse
// avant meme la verification du mot de passe (LockedException).
public class FournisseurAuthentificationLimite implements AuthenticationProvider {

    private final AuthenticationProvider delegue;
    private final LimiteurTentativesConnexion limiteur;
    private final String espace;
    private final UnaryOperator<String> normalisation;

    // espace : "citoyen" ou "back-office", pour que les compteurs des deux
    // populations soient distincts. normalisation : rend equivalentes les
    // ecritures d'un meme identifiant ("77 123 45 67" et "771234567").
    public FournisseurAuthentificationLimite(AuthenticationProvider delegue, LimiteurTentativesConnexion limiteur,
                                             String espace, UnaryOperator<String> normalisation) {
        this.delegue = delegue;
        this.limiteur = limiteur;
        this.espace = espace;
        this.normalisation = normalisation;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        String identifiant = authentication.getName() == null ? "" : authentication.getName();
        String cle = espace + ":" + normalisation.apply(identifiant.trim()).toLowerCase(Locale.ROOT);
        if (limiteur.estBloque(cle)) {
            throw new LockedException("Trop de tentatives de connexion : reessayez dans "
                    + LimiteurTentativesConnexion.DUREE_BLOCAGE.toMinutes() + " minutes.");
        }
        try {
            Authentication resultat = delegue.authenticate(authentication);
            limiteur.succes(cle);
            return resultat;
        } catch (BadCredentialsException e) {
            // Identifiant inconnu ou mauvais mot de passe (Spring ne les
            // distingue pas, pour ne pas reveler quels comptes existent).
            limiteur.echec(cle);
            throw e;
        }
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
