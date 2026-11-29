package com.snsecurity.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.snsecurity.model.FichierPreuve;

public interface FichierPreuveRepository extends JpaRepository<FichierPreuve, Long> {

    // Le signalement (et ce qu'il faut pour verifier le perimetre) est charge
    // avec le fichier : PieceJointeController controle l'acces avant l'envoi.
    @EntityGraph(attributePaths = {"signalement", "signalement.categorie", "signalement.agentAssigne",
            "signalement.commune"})
    Optional<FichierPreuve> findByNomStocke(String nomStocke);
}
