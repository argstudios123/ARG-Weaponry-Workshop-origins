package com.arg_studios.arg_weaponry.weapon.effects;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Walks a ray and reports the contiguous fluid segments it crosses.
 *
 * <h2>Why a clip is not enough</h2>
 * <p>A single {@code ClipContext.Fluid.ANY} raycast yields the <em>first</em> fluid it meets. A trajectory that enters
 * water, leaves it through an opening and enters it again would then lose its second segment, and a trajectory that starts
 * inside water would be misreported as a surface impact. This class therefore samples the ray at a fixed small distance,
 * which identifies every entry, exit and re-entry independently.</p>
 *
 * <h2>Separation from gameplay</h2>
 * <p>It only <em>reads</em> {@code getFluidState}. The authoritative damage ray, the block clip and the entity search are
 * not touched, so this can never change a hit, a damage value or a collision result.</p>
 */
public final class HitscanFluidTraversal {

    /** The distance between two samples, in blocks. Small enough to catch a one-block water gap. */
    public static final double SAMPLE_STEP = 0.5D;

    /** The hard sample limit, so a pathological ray cannot stall the server thread. */
    public static final int MAX_SAMPLES = 1024;

    private static final double EPSILON = 1.0E-6D;

    private HitscanFluidTraversal() {
    }

    /** The fluid a sample lies in. */
    public enum FluidKind {
        /** No fluid. */
        NONE,
        /** Water. */
        WATER,
        /** Lava. */
        LAVA
    }

    /**
     * One contiguous fluid segment.
     *
     * @param kind the fluid
     * @param from the point where the ray entered the fluid
     * @param to   the point where the ray left it
     */
    public record Span(FluidKind kind, TrailSampler.Point from, TrailSampler.Point to) {

        /** @return the segment length, in blocks. */
        public double length() {
            return from.distanceTo(to);
        }
    }

    /**
     * The traversal result.
     *
     * @param spans      every fluid segment, in travel order
     * @param entryKind  the fluid first entered from air, or {@link FluidKind#NONE}
     * @param entryPoint where the ray first crossed from air into that fluid, or {@code null}
     */
    public record Result(List<Span> spans, FluidKind entryKind, TrailSampler.Point entryPoint) {

        public Result {
            spans = spans == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(spans));
            entryKind = entryKind == null ? FluidKind.NONE : entryKind;
        }

        /** @return whether the ray crossed an air-to-fluid boundary. */
        public boolean hasSurfaceEntry() {
            return entryPoint != null && entryKind != FluidKind.NONE;
        }
    }

    /**
     * Traverses a ray.
     *
     * @param level the level to read
     * @param start the ray start
     * @param end   the ray end; callers pass the real hit limit so a wall or an entity ends the traversal
     * @return the traversal result, never {@code null}
     */
    public static Result traverse(Level level, Vec3 start, Vec3 end) {
        if (level == null || start == null || end == null) {
            return new Result(List.of(), FluidKind.NONE, null);
        }
        double length = start.distanceTo(end);
        if (length < EPSILON) {
            return new Result(List.of(), FluidKind.NONE, null);
        }
        int samples = Math.max(1, Math.min(MAX_SAMPLES, (int) Math.ceil(length / SAMPLE_STEP)));
        List<Span> spans = new ArrayList<>();
        TrailSampler.Point startPoint = point(start);
        TrailSampler.Point endPoint = point(end);

        FluidKind previous = kindAt(level, startPoint);
        TrailSampler.Point previousPoint = startPoint;
        TrailSampler.Point spanStart = previous == FluidKind.NONE ? null : startPoint;
        FluidKind entryKind = FluidKind.NONE;
        TrailSampler.Point entryPoint = null;

        for (int index = 1; index <= samples; index++) {
            double t = (double) index / (double) samples;
            TrailSampler.Point current = TrailSampler.lerp(startPoint, endPoint, t);
            FluidKind kind = kindAt(level, current);
            if (kind != previous) {
                // The sample step is coarse; bisect the crossing so the reported point is the real surface boundary
                // rather than the first coarse sample (which can be half a block away).
                TrailSampler.Point boundary = refineBoundary(level, previousPoint, current);
                if (previous != FluidKind.NONE && spanStart != null) {
                    spans.add(new Span(previous, spanStart, boundary));
                }
                if (kind != FluidKind.NONE) {
                    spanStart = boundary;
                    if (previous == FluidKind.NONE && entryPoint == null) {
                        entryKind = kind;
                        entryPoint = boundary;
                    }
                } else {
                    spanStart = null;
                }
                previous = kind;
            }
            previousPoint = current;
        }
        if (previous != FluidKind.NONE && spanStart != null) {
            spans.add(new Span(previous, spanStart, endPoint));
        }
        return new Result(spans, entryKind, entryPoint);
    }

    /**
     * Narrows an air/fluid transition to the real boundary.
     *
     * @param level the level to read
     * @param from  a point with one classification
     * @param to    a point with the other classification
     * @return the first point that carries the classification of {@code to}
     */
    private static TrailSampler.Point refineBoundary(Level level, TrailSampler.Point from, TrailSampler.Point to) {
        FluidKind fromKind = kindAt(level, from);
        TrailSampler.Point low = from;
        TrailSampler.Point high = to;
        for (int iteration = 0; iteration < 6; iteration++) {
            TrailSampler.Point middle = new TrailSampler.Point(
                    (low.x() + high.x()) * 0.5D,
                    (low.y() + high.y()) * 0.5D,
                    (low.z() + high.z()) * 0.5D);
            if (kindAt(level, middle) == fromKind) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return high;
    }

    /**
     * @param level the level
     * @param point the sample point
     * @return the fluid at that point
     */
    public static FluidKind kindAt(Level level, TrailSampler.Point point) {
        BlockPos pos = BlockPos.containing(point.x(), point.y(), point.z());
        FluidState fluid = level.getFluidState(pos);
        if (fluid.isEmpty()) {
            return FluidKind.NONE;
        }
        if (fluid.is(FluidTags.WATER)) {
            return FluidKind.WATER;
        }
        if (fluid.is(FluidTags.LAVA)) {
            return FluidKind.LAVA;
        }
        return FluidKind.NONE;
    }

    /**
     * @param tag a fluid tag identifier such as {@code minecraft:water}
     * @return the tag key, for callers that need one
     */
    public static TagKey<Fluid> fluidTag(String tag) {
        return TagKey.create(Registries.FLUID, Identifier.parse(tag));
    }

    private static TrailSampler.Point point(Vec3 vector) {
        return new TrailSampler.Point(vector.x, vector.y, vector.z);
    }
}

