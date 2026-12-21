package com.arg_studios.arg_weaponry.neoforge.platform;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.platform.services.IModRoots;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModFileInfo;

import java.io.IOException;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemAlreadyExistsException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * NeoForge implementation of {@link IModRoots}.
 *
 * <p>In NeoForge 26.3 the mod file exposes its file tree through {@code IModFile#getContents()};
 * {@code JarContents#getContentRoots()} is the direct equivalent of Fabric's mod root paths and
 * covers both archives and development output directories.</p>
 */
public class NeoForgeModRoots implements IModRoots {

    @Override
    public List<Path> getContentRootPaths() {
        IModFileInfo fileInfo = ModList.get().getModFileById(Constants.MOD_ID);
        if (fileInfo == null) {
            Constants.LOG.warn("[ARG] NeoForge does not know a mod file for '{}'; content packs cannot be located",
                    Constants.MOD_ID);
            return List.of();
        }
        // [Fix] In a released jar, JarContents#getContentRoots() returns the path of the .jar file itself, not a folder
        // inside it (only development output folders are real directories). Walking a .jar file as if it were a folder
        // finds nothing, so the bundled content pack was never installed and no weapons or creative tabs appeared in a
        // built game, while a development run worked. Each archive is therefore opened as a zip file system and its root
        // is reported instead - the same kind of path Fabric's getRootPaths() returns.
        List<Path> roots = new ArrayList<>();
        for (Path root : fileInfo.getFile().getContents().getContentRoots()) {
            roots.add(Files.isRegularFile(root) ? archiveRoot(root) : root);
        }
        return List.copyOf(roots);
    }

    /**
     * Opens an archive as a zip file system and returns its root. The file system stays open for the whole session,
     * because the returned paths are read while content packs are installed and scanned. When the archive is already open
     * (for example on a second call), the existing file system is reused.
     */
    private static Path archiveRoot(Path archive) {
        URI uri = URI.create("jar:" + archive.toUri());
        try {
            FileSystem fileSystem;
            try {
                fileSystem = FileSystems.newFileSystem(uri, Map.of());
            } catch (FileSystemAlreadyExistsException alreadyOpen) {
                fileSystem = FileSystems.getFileSystem(uri);
            }
            return fileSystem.getPath("/");
        } catch (IOException | RuntimeException failure) {
            Constants.LOG.error("[ARG] The mod archive {} could not be opened; its bundled content packs cannot be located",
                    archive, failure);
            return archive;
        }
    }
}
