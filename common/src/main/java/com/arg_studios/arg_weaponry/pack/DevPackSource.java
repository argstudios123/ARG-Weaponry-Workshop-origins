package com.arg_studios.arg_weaponry.pack;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.install.BundledPackInstaller;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * The development-only bridge between the content pack in the source tree and the copy the running game reads.
 *
 * <h2>Why this exists</h2>
 * <p>A development client reads the pack from the game directory ({@code runs/client/arg_weaponry/arg_default_pack}), which
 * the mod installs from its bundled resources. {@link BundledPackInstaller} deliberately never overwrites a folder that was
 * edited locally - that is what protects a player's own changes - so in a checkout the installed copy silently drifts from
 * {@code common/src/main/resources}: an edit made in the source tree never reaches the game, and an edit made in game (a
 * Display Editor export) lives only in the run folder.</p>
 *
 * <p>In a development checkout both directions are bridged instead: {@link #syncIntoInstalled} copies the source pack over
 * the installed copy on every launch, and {@link #copyWrittenFile} mirrors a Display Editor write into the installed copy so
 * it is visible on the next resource reload. Nothing is ever deleted, so content that only exists in the run folder
 * (development weapons, local experiments) is left alone.</p>
 *
 * <h2>Released jars</h2>
 * <p>{@link #findSourcePack} only answers when the repository's pack folder can be found above the game directory. In a
 * normal installation it cannot, so every method here is a no-op and the game behaves exactly as it always has.</p>
 */
public final class DevPackSource {

    /** The source packs directory, relative to the repository root. */
    public static final String SOURCE_PACKS = "common/src/main/resources/assets/arg_weaponry/weapon_packs";

    /** How many parent directories are searched for the repository root above the game directory. */
    private static final int MAX_ANCESTORS = 4;

    private DevPackSource() {
    }

    /**
     * @param gameDirectory the Minecraft game directory, may be {@code null}
     * @param packId        the content pack id
     * @return the pack folder in the source tree, or {@code null} when this is not a development checkout
     */
    public static Path findSourcePack(Path gameDirectory, String packId) {
        if (gameDirectory == null || packId == null || packId.isBlank()) {
            return null;
        }
        Path directory = gameDirectory.toAbsolutePath().normalize();
        for (int depth = 0; depth <= MAX_ANCESTORS && directory != null; depth++) {
            Path candidate = directory.resolve(SOURCE_PACKS).resolve(packId);
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
            directory = directory.getParent();
        }
        return null;
    }

    /**
     * @param gameDirectory the Minecraft game directory, may be {@code null}
     * @param packId        the content pack id
     * @return the installed copy the game reads, or {@code null} when the game directory is unknown
     */
    public static Path installedPack(Path gameDirectory, String packId) {
        if (gameDirectory == null || packId == null || packId.isBlank()) {
            return null;
        }
        return BundledPackInstaller.installRoot(gameDirectory).resolve(packId);
    }

    /**
     * Copies the source pack over the installed copy, in a development checkout only.
     *
     * <p>A file is copied when it is missing or its bytes differ; files that exist only in the installed copy are kept and
     * nothing is ever deleted. This runs once per launch, before the packs are scanned.</p>
     *
     * @param gameDirectory the Minecraft game directory, may be {@code null}
     * @param packId        the content pack id
     * @return how many files were copied; {@code 0} outside a development checkout
     */
    public static int syncIntoInstalled(Path gameDirectory, String packId) {
        Path source = findSourcePack(gameDirectory, packId);
        Path installed = installedPack(gameDirectory, packId);
        if (source == null || installed == null) {
            return 0;
        }
        AtomicInteger copied = new AtomicInteger();
        try (Stream<Path> walk = Files.walk(source)) {
            for (Path path : walk.toList()) {
                if (Files.isDirectory(path)) {
                    continue;
                }
                Path relative = source.relativize(path);
                if (copyIfDifferent(path, installed.resolve(relative.toString()))) {
                    copied.incrementAndGet();
                }
            }
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] Development content sync of '{}' failed: {}", packId, exception.getMessage());
            return copied.get();
        }
        if (copied.get() > 0) {
            Constants.LOG.info("[ARG] Development content sync: {} file(s) copied from the source pack '{}' into the "
                    + "installed copy the game reads ({})", copied.get(), packId, installed);
        }
        return copied.get();
    }

    /**
     * Mirrors one file a developer just wrote in the source pack into the installed copy the running game reads.
     *
     * @param gameDirectory the Minecraft game directory, may be {@code null}
     * @param packId        the content pack id
     * @param written       the file that was written, may be {@code null}
     * @return whether the installed copy was updated
     */
    public static boolean copyWrittenFile(Path gameDirectory, String packId, Path written) {
        Path source = findSourcePack(gameDirectory, packId);
        Path installed = installedPack(gameDirectory, packId);
        if (source == null || installed == null || written == null) {
            return false;
        }
        Path relative;
        try {
            relative = source.relativize(written.toAbsolutePath().normalize());
        } catch (IllegalArgumentException outsideTree) {
            return false;
        }
        if (relative.startsWith("..")) {
            return false;
        }
        try {
            return copyIfDifferent(written, installed.resolve(relative.toString()));
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] Could not mirror '{}' into the installed pack: {}", written,
                    exception.getMessage());
            return false;
        }
    }

    /**
     * @param file a file, may be {@code null}
     * @return whether that file lives in the repository's source pack tree
     */
    public static boolean isInsideSourcePack(Path file) {
        return file != null && file.toAbsolutePath().normalize().toString()
                .replace('\\', '/').contains("/" + SOURCE_PACKS + "/");
    }

    /**
     * @param source the file to copy from
     * @param target the file to copy to
     * @return whether the target was written
     * @throws IOException when a file cannot be read or written
     */
    private static boolean copyIfDifferent(Path source, Path target) throws IOException {
        if (Files.isRegularFile(target) && Files.size(target) == Files.size(source)
                && Files.mismatch(source, target) == -1L) {
            return false;
        }
        Files.createDirectories(target.getParent());
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        return true;
    }
}
