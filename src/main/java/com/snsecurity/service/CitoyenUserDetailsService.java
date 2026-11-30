package com.snsecurity.service;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.snsecurity.model.Citoyen;
import com.snsecurity.model.Role;

import lombok.RequiredArgsConstructor;

// Authentification des citoyens (chaine de securite /citoyen/**), distincte
// de celle du back-office : un citoyen n'obtient jamais que ROLE_CITOYEN.
// Le nom d'utilisateur retenu est le telephone normalise, quel que soit
// l'identifiant saisi (telephone ou e-mail).
@Service
@RequiredArgsConstructor
public class CitoyenUserDetailsService implements UserDetailsService {

    private final CitoyenService citoyenService;

    @Override
    public UserDetails loadUserByUsername(String identifiant) throws UsernameNotFoundException {
        Citoyen citoyen = citoyenService.trouverParIdentifiant(identifiant)
                .orElseThrow(() -> new UsernameNotFoundException("Citoyen introuvable"));
        return User.builder()
                .username(citoyen.getTelephone())
                .password(citoyen.getMotDePasse())
                .authorities(Role.AUTORITE_CITOYEN)
                .disabled(!citoyen.isActif())
                .build();
    }
}
