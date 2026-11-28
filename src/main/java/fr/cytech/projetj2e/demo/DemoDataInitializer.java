package fr.cytech.projetj2e.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Charge les données de démonstration au démarrage si app.demo.enabled=true (T46).
 * Activé par défaut dans le profil h2 (démo et recette), désactivé ailleurs : ne jamais l'activer en production,
 * les comptes de démo partagent un mot de passe connu.
 */
@Component
@ConditionalOnProperty(name = "app.demo.enabled", havingValue = "true")
public class DemoDataInitializer implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(DemoDataInitializer.class);

    private final DemoDataSeeder seeder;

    public DemoDataInitializer(DemoDataSeeder seeder) {
        this.seeder = seeder;
    }

    @Override
    public void run(ApplicationArguments args) {
        DemoDataSeeder.Result result = seeder.seed();
        LOG.info("Données de démo : Atelier Nova {}, Horizon Logistique {}, {} contenu(s) restauré(s).",
                result.novaCreated() ? "créée" : "déjà présente",
                result.horizonCreated() ? "créée" : "déjà présente",
                result.restoredContents());
    }
}
