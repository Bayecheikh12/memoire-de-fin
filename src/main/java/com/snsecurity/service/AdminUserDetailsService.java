package com.snsecurity.service;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.snsecurity.model.UtilisateurAdmin;
import com.snsecurity.repository.UtilisateurAdminRepository;

import lombok.RequiredArgsConstructor;

// Adapte UtilisateurAdmin (notre entite JPA) vers UserDetails (le contrat
// attendu par Spring Security). On reutilise la classe User fournie par le
// framework plutot que d'ecrire une implementation maison de UserDetails.
@Service
@RequiredArgsConstructor
public class AdminUserDetailsService implements UserDetailsService {

    private final UtilisateurAdminRepository utilisateurAdminRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        UtilisateurAdmin admin = utilisateurAdminRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Utilisateur introuvable : " + username));

        // Les comptes d'une commune desactivee par le super-administrateur ne
        // peuvent plus se connecter (le super-administrateur n'a pas de commune).
        boolean communeActive = admin.getCommune() == null || admin.getCommune().isActif();

        return User.builder()
                .username(admin.getUsername())
                .password(admin.getPassword())
                .authorities(admin.getRole().getAuthority())
                .disabled(!admin.isActif() || !communeActive)
                .build();
    }
}
