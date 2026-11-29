package com.snsecurity.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.snsecurity.model.Commune;

public interface CommuneRepository extends JpaRepository<Commune, Long> {

    Optional<Commune> findByCode(String code);

    Optional<Commune> findByNomIgnoreCase(String nom);

    List<Commune> findAllByOrderByNomAsc();

    // Communes proposees aux citoyens (formulaire, inscription).
    List<Commune> findByActifTrueOrderByNomAsc();
}
