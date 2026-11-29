package com.snsecurity.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.snsecurity.model.HistoriqueStatut;

public interface HistoriqueStatutRepository extends JpaRepository<HistoriqueStatut, Long> {

    // Du plus ancien au plus recent : l'ordre de lecture d'une frise.
    List<HistoriqueStatut> findBySignalementIdOrderByDateAscIdAsc(Long signalementId);
}
