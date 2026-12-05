package com.arg_studios.arg_weaponry.attachment.registry;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.pack.ContentPack;

import java.util.List;

/**
 * The outcome of one content-pack attachment pass.
 *
 * <p>Accepted entries are pairs of the owning pack and the definition: an attachment's model and texture are resolved
 * inside the pack that supplied it, so the pack has to travel with the definition. That is the same shape the weapon
 * loader produces ({@code WeaponLoadResult.LoadedWeapon}).</p>
 *
 * @param definitions the accepted definitions, in load order
 * @param rejected    the definitions that were skipped, with the reason
 */
public record AttachmentLoadResult(List<LoadedAttachment> definitions, List<RejectedDefinition> rejected) {

    public AttachmentLoadResult {
        definitions = List.copyOf(definitions);
        rejected = List.copyOf(rejected);
    }

    /** @return an empty result, used before the first load and by tests. */
    public static AttachmentLoadResult empty() {
        return new AttachmentLoadResult(List.of(), List.of());
    }

    /**
     * One accepted definition and the pack it came from.
     *
     * @param pack       the content pack
     * @param definition the parsed definition
     */
    public record LoadedAttachment(ContentPack pack, AttachmentDefinition definition) {

        public LoadedAttachment {
            if (pack == null || definition == null) {
                throw new IllegalArgumentException("A loaded attachment needs a pack and a definition");
            }
        }
    }

    /**
     * One rejected definition file.
     *
     * @param packId the content pack
     * @param source the pack-relative path of the file
     * @param reason the human readable reason it was rejected
     */
    public record RejectedDefinition(String packId, String source, String reason) {
    }
}

