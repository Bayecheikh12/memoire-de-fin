package com.snsecurity.model;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// Stocke le role sous sa forme d'autorite ("ROLE_ADMIN", "ROLE_AGENT") :
// c'est le format deja present en base pour le compte admin initial, on
// reste donc compatible sans migration de donnees.
@Converter
public class RoleConverter implements AttributeConverter<Role, String> {

    @Override
    public String convertToDatabaseColumn(Role role) {
        return role == null ? null : role.getAuthority();
    }

    @Override
    public Role convertToEntityAttribute(String valeur) {
        return valeur == null ? null : Role.valueOf(valeur.replaceFirst("^ROLE_", ""));
    }
}
