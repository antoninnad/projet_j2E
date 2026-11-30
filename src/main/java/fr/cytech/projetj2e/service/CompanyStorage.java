package fr.cytech.projetj2e.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import fr.cytech.projetj2e.exception.StorageException;
import fr.cytech.projetj2e.model.Company;
import fr.cytech.projetj2e.model.File;

/**
 * Cloisonnement du stockage disque par entreprise (T08).
 *
 * Arborescence : {app.storage.root}/companies/{idEntreprise}/{uuid}
 * - le répertoire racine est privé, hors des ressources statiques servies par Spring ;
 * - le nom sur disque est un UUID généré par le serveur, jamais le nom envoyé par le client ;
 * - File.storagePath contient le chemin relatif, qui ne doit jamais être renvoyé au client ;
 * - resolve() refuse tout chemin qui sortirait du répertoire de l'entreprise du fichier.
 *
 * store() écrit un contenu importé (T21) ; la lecture des contenus est faite par T22 à partir de ces chemins.
 */
@Component
public class CompanyStorage {

    private static final String COMPANIES_DIR = "companies";
    private static final Logger LOG = LoggerFactory.getLogger(CompanyStorage.class);

    /** Contenu écrit : chemin relatif à enregistrer dans File.storagePath et nombre d'octets réellement écrits. */
    public record StoredContent(String storagePath, long size) {}

    private final Path root;

    public CompanyStorage(@Value("${app.storage.root:./storage}") String root) {
        this.root = Paths.get(root).toAbsolutePath().normalize();
    }

    public Path getRoot() {
        return root;
    }

    /** Répertoire privé d'une entreprise enregistrée. */
    public Path companyDirectory(Company company) {
        return root.resolve(COMPANIES_DIR).resolve(String.valueOf(requireCompanyId(company)));
    }

    /** Nouveau chemin relatif, unique, à enregistrer dans File.storagePath. */
    public String newStoragePath(Company company) {
        return COMPANIES_DIR + "/" + requireCompanyId(company) + "/" + UUID.randomUUID();
    }

    /** Chemin absolu du contenu d'un fichier, garanti dans le répertoire de son entreprise. */
    public Path resolve(File file) {
        Path companyDir = companyDirectory(file.getCompany());
        String storagePath = file.getStoragePath();
        if (storagePath == null || storagePath.isBlank()) {
            throw new IllegalStateException("Le fichier n'a pas de chemin de stockage.");
        }
        Path path = root.resolve(storagePath).normalize();
        if (!path.startsWith(companyDir) || path.equals(companyDir)) {
            throw new IllegalStateException("Chemin de stockage hors de l'espace de l'entreprise.");
        }
        return path;
    }

    /**
     * Écrit un contenu dans le répertoire de l'entreprise sous un nom UUID (T21).
     * Dans une transaction, le contenu est effacé si elle est annulée : la base reste la référence
     * et aucun fichier orphelin n'est laissé sur le disque. Un échec d'écriture efface le contenu partiel.
     */
    public StoredContent store(Company company, InputStream content) {
        String storagePath = newStoragePath(company);
        Path target = root.resolve(storagePath).normalize();
        try {
            Files.createDirectories(target.getParent());
            long size = Files.copy(content, target);
            deleteOnRollback(target);
            return new StoredContent(storagePath, size);
        } catch (IOException exception) {
            deleteNow(List.of(target));
            throw new StorageException("Le fichier n'a pas pu être enregistré.", exception);
        }
    }

    /**
     * Réécrit le contenu d'un fichier existant à son chemin enregistré (T46 : réparation des contenus de démo).
     * N'est jamais utilisé pour une écriture utilisateur, qui passe par store().
     */
    public void writeExisting(File file, byte[] content) {
        Path target = resolve(file);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException exception) {
            throw new StorageException("Le contenu n'a pas pu être restauré.", exception);
        }
    }

    /**
     * Supprime des contenus du disque une fois la transaction validée (T20, T23).
     * La base reste la référence : si la transaction est annulée, rien n'est supprimé ;
     * hors transaction, la suppression est immédiate. Un échec disque est journalisé
     * sans annuler la suppression en base (le contenu devient orphelin, jamais accessible).
     */
    public void deleteAfterCommit(Collection<Path> contents) {
        List<Path> paths = List.copyOf(contents);
        if (paths.isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteNow(paths);
                }
            });
        } else {
            deleteNow(paths);
        }
    }

    /** Supprime le répertoire privé d'une entreprise après la suppression validée en base. */
    public void deleteCompanyAfterCommit(Long companyId) {
        Path companiesRoot = root.resolve(COMPANIES_DIR).normalize();
        Path directory = companiesRoot.resolve(String.valueOf(companyId)).normalize();
        if (companyId == null || companyId <= 0 || !directory.startsWith(companiesRoot)
                || directory.equals(companiesRoot)) {
            throw new IllegalArgumentException("L'identifiant de l'entreprise est invalide.");
        }

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteDirectory(directory);
                }
            });
        } else {
            deleteDirectory(directory);
        }
    }

    private void deleteOnRollback(Path path) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    deleteNow(List.of(path));
                }
            }
        });
    }

    private void deleteNow(List<Path> paths) {
        for (Path path : paths) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException exception) {
                LOG.warn("Contenu non supprimé du stockage : {}", root.relativize(path), exception);
            }
        }
    }

    private void deleteDirectory(Path directory) {
        if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException exception) {
                    LOG.warn("Répertoire d'entreprise non supprimé du stockage : {}",
                            root.relativize(path), exception);
                }
            });
        } catch (IOException exception) {
            LOG.warn("Répertoire d'entreprise non parcouru dans le stockage : {}",
                    root.relativize(directory), exception);
        }
    }

    private static Long requireCompanyId(Company company) {
        if (company == null || company.getId() == null) {
            throw new IllegalArgumentException("L'entreprise doit être enregistrée.");
        }
        return company.getId();
    }
}
