package com.snsecurity.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.snsecurity.model.Citoyen;

public interface CitoyenRepository extends JpaRepository<Citoyen, Long> {

    @EntityGraph(attributePaths = {"commune"})
    Optional<Citoyen> findByTelephone(String telephone);

    @EntityGraph(attributePaths = {"commune"})
    Optional<Citoyen> findByEmail(String email);

    boolean existsByTelephone(String telephone);

    boolean existsByEmail(String email);
}
