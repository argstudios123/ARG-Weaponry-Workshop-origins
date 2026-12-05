package com.arg_studios.arg_weaponry.attachment.connector;

import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;

import java.util.Objects;

/**
 * Everything needed to resolve one host's connectors, without the host definition itself.
 *
 * <h2>Why this exists</h2>
 * <p>Reading a host's geometry needs exactly four facts: the content pack, the display resource that names the model, a
 * name for diagnostics and the compatibility policy the host declares. Passing a whole {@code WeaponDefinition} for that
 * was convenient but coupled connector resolution to a type that carries gameplay data - and that coupling made the path
 * impossible to test headlessly, because building a definition initialises {@code FireMode} and therefore Minecraft's
 * codec classes.</p>
 *
 * <p>Nested hosts (an attachment hosting another attachment) already describe themselves this way, so both kinds of host
 * now go through one small value instead of two code paths.</p>
 *
 * @param pack        the content pack that owns the host's resources
 * @param displayId   the display resource that names the host's model, or {@code null} when the host declares none
 * @param hostName    the name used in diagnostics, for example {@code arg_pack:m100_dmr}
 * @param fileIdentity the host's own file identity, used as the diagnostic scope
 * @param policy      the compatibility policy the host declares
 */
public record HostSource(ContentPack pack, ResourceId displayId, String hostName, ResourceId fileIdentity,
                         AttachmentCompatibilityPolicy policy) {

    public HostSource {
        Objects.requireNonNull(pack, "A host source needs its content pack");
        Objects.requireNonNull(hostName, "A host source needs a name for diagnostics");
        policy = policy == null ? AttachmentCompatibilityPolicy.permissive() : policy;
        fileIdentity = fileIdentity == null ? displayId : fileIdentity;
    }

    /**
     * Adapts a weapon definition to a host source.
     *
     * @param pack       the weapon's content pack
     * @param definition the weapon definition, may be {@code null}
     * @return the host source, or {@code null} when the definition is missing
     */
    public static HostSource of(ContentPack pack, WeaponDefinition definition) {
        if (pack == null || definition == null) {
            return null;
        }
        String name = definition.authoritativeId() == null
                ? definition.fileIdentity().asString() : definition.authoritativeId().asString();
        return new HostSource(pack, definition.display(), name, definition.fileIdentity(),
                WeaponAttachmentCompatibility.of(definition).policy());
    }

    /** @return the label used as the diagnostic scope. */
    public String sourceLabel() {
        return fileIdentity == null ? hostName : fileIdentity.asString();
    }
}
