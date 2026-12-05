package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackSource;
import com.arg_studios.arg_weaponry.pack.PackMetadata;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;

/**
 * Copies the mod's own default content pack out of the test classpath into a temporary directory.
 *
 * <p>The content loaders read <em>files</em>, never classpath streams, which is exactly what the game does with an
 * installed pack. Copying first therefore lets a test exercise the real loader, the real discovery order and the real
 * resource resolution instead of a stand-in.</p>
 */
final class ShippedPackFixture {

    /** Where the bundled default pack lives inside the mod's resources. */
    static final String BUNDLED_PACK = "assets/arg_weaponry/weapon_packs/arg_default_pack";

    /** The pack identity of the bundled default pack. */
    static final String PACK_ID = "arg_default_pack";

    /** The single resource namespace the bundled pack provides. */
    static final String NAMESPACE = "arg_pack";

    private ShippedPackFixture() {
    }

    /**
     * @param root a temporary directory
     * @return the copied pack, ready to be handed to the content loaders
     * @throws IOException        when the copy fails
     * @throws URISyntaxException when the classpath resource cannot be addressed as a path
     */
    static ContentPack copyInto(Path root) throws IOException, URISyntaxException {
        URL resource = ShippedPackFixture.class.getClassLoader().getResource(BUNDLED_PACK);
        assertNotNull(resource, "the shipped pack " + BUNDLED_PACK + " is not on the test classpath");
        Path source = Path.of(resource.toURI());
        Path target = root.resolve(PACK_ID);
        try (Stream<Path> walk = Files.walk(source)) {
            for (Path path : walk.toList()) {
                Path destination = target.resolve(source.relativize(path).toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                } else {
                    Files.createDirectories(destination.getParent());
                    try (InputStream in = Files.newInputStream(path)) {
                        Files.copy(in, destination, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        }
        return pack(target);
    }

    /**
     * @param root a pack directory
     * @return the pack descriptor for it
     */
    static ContentPack pack(Path root) {
        return new ContentPack(PACK_ID, ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, PACK_ID, null, null), root, List.of(NAMESPACE));
    }
}
