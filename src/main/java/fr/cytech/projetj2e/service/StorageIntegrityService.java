package fr.cytech.projetj2e.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.cytech.projetj2e.model.File;
import fr.cytech.projetj2e.repository.FileRepository;

/**
 * Cohérence entre la base et le stockage disque (T46), vérifiée au démarrage et après une restauration :
 * chaque fichier enregistré doit avoir son contenu, et tout contenu sur le disque doit appartenir à un fichier.
 * Un contenu manquant rend le fichier illisible (500) ; un contenu orphelin est inaccessible mais occupe de la place.
 */
@Service
public class StorageIntegrityService {

    /** Bilan : missing = identifiants des fichiers sans contenu ; orphans = contenus sans fichier (chemins relatifs). */
    public record Report(int files, List<Long> missing, List<String> orphans) {
        public boolean consistent() {
            return missing.isEmpty() && orphans.isEmpty();
        }
    }

    private static final Logger LOG = LoggerFactory.getLogger(StorageIntegrityService.class);

    private final FileRepository files;
    private final CompanyStorage storage;
    private final boolean verifyOnStartup;

    public StorageIntegrityService(FileRepository files, CompanyStorage storage,
                                   @Value("${app.storage.verify-on-startup:true}") boolean verifyOnStartup) {
        this.files = files;
        this.storage = storage;
        this.verifyOnStartup = verifyOnStartup;
    }

    @Transactional(readOnly = true)
    public Report check() {
        List<File> all = files.findAll();
        Set<Path> referenced = new HashSet<>();
        List<Long> missing = all.stream()
                .filter(file -> {
                    Path path = storage.resolve(file);
                    referenced.add(path);
                    return !Files.isRegularFile(path);
                })
                .map(File::getId)
                .toList();
        List<String> orphans = List.of();
        Path companies = storage.getRoot().resolve("companies");
        if (Files.isDirectory(companies)) {
            try (Stream<Path> stored = Files.walk(companies)) {
                orphans = stored.filter(Files::isRegularFile)
                        .filter(path -> !referenced.contains(path.toAbsolutePath().normalize()))
                        .map(path -> storage.getRoot().relativize(path).toString())
                        .sorted()
                        .toList();
            } catch (IOException exception) {
                LOG.warn("Stockage non parcouru pour la vérification", exception);
            }
        }
        return new Report(all.size(), missing, orphans);
    }

    /** Une ligne dans le journal au démarrage : à lire après une restauration (voir docs/T46_DONNEES_ET_SAUVEGARDE.md). */
    @EventListener(ApplicationReadyEvent.class)
    public void verifyOnStartup() {
        if (!verifyOnStartup) {
            return;
        }
        Report report = check();
        if (report.consistent()) {
            LOG.info("Stockage vérifié : {} fichier(s), aucun contenu manquant, aucun contenu orphelin.", report.files());
        } else {
            LOG.warn("Stockage incohérent : {} fichier(s), {} contenu(s) manquant(s) (fichiers {}), {} contenu(s) orphelin(s).",
                    report.files(), report.missing().size(), report.missing(), report.orphans().size());
        }
    }
}
