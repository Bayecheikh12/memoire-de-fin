package com.snsecurity.config;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

// Limitation des tentatives de connexion (anti force brute) : apres
// MAX_ECHECS echecs consecutifs pour un meme identifiant, celui-ci est bloque
// pendant DUREE_BLOCAGE, meme si le bon mot de passe est ensuite saisi.
// Une connexion reussie remet le compteur a zero.
// Etat en memoire : suffisant pour une instance unique (remis a zero au
// redemarrage). Pour plusieurs instances, il faudrait un stockage partage.
@Component
public class LimiteurTentativesConnexion {

    private static final Logger log = LoggerFactory.getLogger(LimiteurTentativesConnexion.class);

    public static final int MAX_ECHECS = 5;
    public static final Duration DUREE_BLOCAGE = Duration.ofMinutes(15);

    private final Map<String, Etat> etats = new ConcurrentHashMap<>();
    private final Clock horloge;

    public LimiteurTentativesConnexion() {
        this(Clock.systemUTC());
    }

    LimiteurTentativesConnexion(Clock horloge) {
        this.horloge = horloge;
    }

    public boolean estBloque(String cle) {
        Etat etat = etats.get(cle);
        if (etat == null || etat.bloqueJusqua == null) {
            return false;
        }
        if (Instant.now(horloge).isAfter(etat.bloqueJusqua)) {
            etats.remove(cle);
            return false;
        }
        return true;
    }

    public void echec(String cle) {
        Etat etat = etats.compute(cle, (k, e) -> {
            Etat nouvel = e == null ? new Etat() : e;
            nouvel.echecs++;
            if (nouvel.echecs >= MAX_ECHECS) {
                nouvel.bloqueJusqua = Instant.now(horloge).plus(DUREE_BLOCAGE);
            }
            return nouvel;
        });
        if (etat.echecs == MAX_ECHECS) {
            log.warn("Identifiant bloque {} minutes apres {} echecs de connexion : {}",
                    DUREE_BLOCAGE.toMinutes(), MAX_ECHECS, cle);
        }
    }

    public void succes(String cle) {
        etats.remove(cle);
    }

    private static final class Etat {
        private int echecs;
        private Instant bloqueJusqua;
    }
}
