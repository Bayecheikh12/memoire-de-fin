package com.snsecurity.model;

// Profils du back-office :
// - SUPER_ADMIN : sans commune ; cree les communes et leurs administrateurs,
//   consulte les statistiques de toutes les communes.
// - ADMIN : voit tout dans SA commune, s'occupe des categories et des comptes
//   de sa commune, assigne les signalements.
// - AGENT : ne voit que les signalements de ses categories (ou qui lui sont
//   assignes) dans sa commune, et peut en changer le statut.
// Le citoyen n'est pas un compte du back-office : il a sa propre entite
// (Citoyen) et l'autorite ROLE_CITOYEN (voir CitoyenUserDetailsService).
public enum Role {
    SUPER_ADMIN("Super-administrateur"),
    ADMIN("Administrateur"),
    AGENT("Agent");

    public static final String AUTORITE_CITOYEN = "ROLE_CITOYEN";

    // Roles qu'un administrateur de commune peut attribuer.
    public static final java.util.List<Role> ROLES_COMMUNE = java.util.List.of(ADMIN, AGENT);

    private final String libelle;

    Role(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() {
        return libelle;
    }

    // Nom d'autorite attendu par Spring Security (hasRole("ADMIN") <=> "ROLE_ADMIN")
    public String getAuthority() {
        return "ROLE_" + name();
    }
}
