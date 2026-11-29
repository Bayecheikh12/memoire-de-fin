package com.snsecurity.config;

import java.sql.DatabaseMetaData;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.snsecurity.model.Commune;
import com.snsecurity.model.Role;
import com.snsecurity.repository.CategorieRepository;
import com.snsecurity.repository.SignalementRepository;
import com.snsecurity.repository.UtilisateurAdminRepository;
import com.snsecurity.service.CommuneService;

import lombok.RequiredArgsConstructor;

// Passage au multi-communes, execute a chaque demarrage AVANT DataInitializer
// (idempotent : ne touche que ce qui n'est pas encore migre).
// 1. Cree la commune pilote (Thiaroye-sur-Mer) si elle n'existe pas.
// 2. Lui rattache toutes les donnees existantes sans commune : signalements,
//    categories, comptes admin/agent (jamais le super-administrateur).
// 3. Sous PostgreSQL, supprime l'ancienne contrainte d'unicite globale sur
//    categories.nom : desormais un nom n'est unique que dans une commune.
// Les nouvelles colonnes sont ajoutees par Hibernate (ddl-auto=update).
@Component
@Order(1)
@RequiredArgsConstructor
public class CommuneMigration implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(CommuneMigration.class);

    // Requete statique (aucune concatenation cote Java) : le nom de la
    // contrainte est lu dans le catalogue PostgreSQL et cite par format('%I').
    private static final String SUPPRIMER_UNICITE_GLOBALE_NOM_CATEGORIE = """
            DO $$
            DECLARE c record;
            BEGIN
              FOR c IN
                SELECT con.conname
                FROM pg_constraint con
                JOIN pg_class rel ON rel.oid = con.conrelid
                JOIN pg_attribute att ON att.attrelid = rel.oid AND att.attnum = ANY (con.conkey)
                WHERE rel.relname = 'categories' AND con.contype = 'u'
                  AND array_length(con.conkey, 1) = 1 AND att.attname = 'nom'
              LOOP
                EXECUTE format('ALTER TABLE categories DROP CONSTRAINT %I', c.conname);
              END LOOP;
            END $$
            """;

    private final CommuneService communeService;
    private final SignalementRepository signalementRepository;
    private final CategorieRepository categorieRepository;
    private final UtilisateurAdminRepository utilisateurAdminRepository;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    @Override
    public void run(String... args) {
        if (estPostgreSql()) {
            jdbcTemplate.execute(SUPPRIMER_UNICITE_GLOBALE_NOM_CATEGORIE);
        }
        transactionTemplate.executeWithoutResult(statut -> {
            Commune pilote = communeService.communePiloteOuCreer();
            int signalements = signalementRepository.rattacherSansCommune(pilote);
            int categories = categorieRepository.rattacherSansCommune(pilote);
            int comptes = utilisateurAdminRepository.rattacherSansCommune(pilote, Role.SUPER_ADMIN);
            if (signalements + categories + comptes > 0) {
                log.info("Migration multi-communes : {} signalement(s), {} categorie(s) et {} compte(s) rattaches a {}",
                        signalements, categories, comptes, pilote.getNom());
            }
        });
    }

    private boolean estPostgreSql() {
        String produit = jdbcTemplate.execute((ConnectionCallback<String>) connexion -> {
            DatabaseMetaData meta = connexion.getMetaData();
            return meta.getDatabaseProductName();
        });
        return produit != null && produit.toLowerCase().contains("postgresql");
    }
}
