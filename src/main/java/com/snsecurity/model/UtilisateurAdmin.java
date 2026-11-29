package com.snsecurity.model;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// Entite JPA simple : elle ne porte AUCUNE logique Spring Security
// (pas de "implements UserDetails" ici). L'adaptation vers UserDetails
// est faite dans AdminUserDetailsService, pour garder ce modele
// independant du framework de securite.
// Le nom historique "UtilisateurAdmin" est conserve (table existante),
// mais l'entite represente tout compte du back-office : admin ou agent.
@Entity
@Table(name = "utilisateurs_admin")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class UtilisateurAdmin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    // Hash BCrypt (~60 caracteres) - jamais le mot de passe en clair.
    // Pas de @ToString sur cette classe : on evite tout risque de log accidentel.
    @Column(nullable = false, length = 100)
    private String password;

    @Column(length = 100)
    private String nomComplet;

    @Column(unique = true, length = 150)
    private String email;

    @Builder.Default
    @Convert(converter = RoleConverter.class)
    @Column(nullable = false, length = 30)
    private Role role = Role.ADMIN;

    // Commune du compte ; null uniquement pour le super-administrateur.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "commune_id")
    private Commune commune;

    // Perimetre d'un agent : il ne voit que les signalements de ces
    // categories (plus ceux qui lui sont assignes nommement). Ignore pour
    // un ADMIN, qui voit tout.
    @Builder.Default
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "utilisateur_categories",
            joinColumns = @JoinColumn(name = "utilisateur_id"),
            inverseJoinColumns = @JoinColumn(name = "categorie_id"))
    private Set<Categorie> categories = new HashSet<>();

    @Builder.Default
    @Column(nullable = false)
    private boolean actif = true;

    @Column(nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @PrePersist
    protected void avantPersist() {
        this.dateCreation = LocalDateTime.now();
    }

    public boolean isSuperAdmin() {
        return role == Role.SUPER_ADMIN;
    }

    public String getNomAffiche() {
        return (nomComplet != null && !nomComplet.isBlank()) ? nomComplet : username;
    }
}
