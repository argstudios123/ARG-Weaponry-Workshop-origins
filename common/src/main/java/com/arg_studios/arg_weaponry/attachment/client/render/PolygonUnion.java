package com.arg_studios.arg_weaponry.attachment.client.render;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Stage 3 and 4 of the aperture pipeline: the exact union of the projected triangles, as oriented boundary loops.
 *
 * <h2>Why not a convex hull</h2>
 * <p>The reference implementation sorts its projected screen points, de-duplicates them and builds a <strong>convex
 * hull</strong>. That is cheap and it removes the stair-stepping of a raster mask, but a hull is the wrong shape for an
 * aperture: it fills every concavity (an L-shaped or notched opening would be opened as its hull), it cannot represent a hole
 * at all, and it is built per geometry entry, so two overlapping parts are not merged either.</p>
 *
 * <p>ARG needs the <em>outline</em> of the union, so this stage computes it exactly:</p>
 * <ol>
 *   <li><strong>Split</strong> every triangle edge where it crosses another edge, so the arrangement has no crossings left
 *   inside a piece. A collinear overlap is split at the other edge's endpoints, which is what makes two cubes sharing a face
 *   or a wall meet cleanly.</li>
 *   <li><strong>De-duplicate</strong> the resulting sub-edges by their endpoints. A seam between two adjacent triangles is the
 *   same sub-edge seen from both sides, so it collapses to one.</li>
 *   <li><strong>Classify</strong>: a sub-edge is on the boundary when one side of it is inside the union and the other side is
 *   outside. The test is a point probe either side of the edge's midpoint against the triangle soup, which is why overlapping
 *   components merge into one opening instead of leaving internal seams.</li>
 *   <li><strong>Orient and chain</strong>: each boundary sub-edge is stored with the inside on its left, then walked end to end
 *   into closed loops. Traversed that way an outer boundary is counter-clockwise and a hole is clockwise, which is how the
 *   caller tells them apart - and, because the loops are the model's own edges, they are exact: no grid, no quantisation, and
 *   a 64-segment authored circle comes out as 64 exact vertices.</li>
 * </ol>
 *
 * <p>Pure and deterministic: {@code double} maths, no Minecraft type, no GPU resource, so every case is asserted headlessly.</p>
 */
public final class PolygonUnion {

    /** Above this many triangles the arrangement is skipped and the raw projection is used; far beyond any real aperture. */
    public static final int MAX_TRIANGLES = 4096;

    private PolygonUnion() {
    }

    /**
     * The boundary loops of the union.
     *
     * @param triangles counter-clockwise projected triangles
     * @return closed loops as flat {@code x, y} arrays; counter-clockwise loops enclose the union, clockwise loops are holes.
     *         Empty when the input has no area or the arrangement could not be closed.
     */
    public static List<double[]> loops(List<ApertureProjection.Triangle> triangles) {
        if (triangles == null || triangles.isEmpty() || triangles.size() > MAX_TRIANGLES) {
            return List.of();
        }
        double minX = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        for (ApertureProjection.Triangle triangle : triangles) {
            minX = Math.min(minX, Math.min(triangle.ax(), Math.min(triangle.bx(), triangle.cx())));
            maxX = Math.max(maxX, Math.max(triangle.ax(), Math.max(triangle.bx(), triangle.cx())));
            minY = Math.min(minY, Math.min(triangle.ay(), Math.min(triangle.by(), triangle.cy())));
            maxY = Math.max(maxY, Math.max(triangle.ay(), Math.max(triangle.by(), triangle.cy())));
        }
        double extent = Math.max(maxX - minX, maxY - minY);
        if (!(extent > 0.0D) || !Double.isFinite(extent)) {
            return List.of();
        }
        // Relative tolerances: 1e-7 of the opening is a ten-thousandth of a model unit on a thousand-unit opening, i.e.
        // invisible, while wide enough to absorb the last bits of a double-precision intersection.
        double epsilon = Math.max(1.0E-12D, extent * 1.0E-9D);
        double snap = Math.max(1.0E-9D, extent * 1.0E-7D);
        double probe = Math.max(snap * 4.0D, extent * 1.0E-6D);

        List<Edge> edges = new ArrayList<>(triangles.size() * 3);
        for (ApertureProjection.Triangle triangle : triangles) {
            edges.add(new Edge(triangle.ax(), triangle.ay(), triangle.bx(), triangle.by()));
            edges.add(new Edge(triangle.bx(), triangle.by(), triangle.cx(), triangle.cy()));
            edges.add(new Edge(triangle.cx(), triangle.cy(), triangle.ax(), triangle.ay()));
        }
        splitAtIntersections(edges, epsilon);
        List<Edge> pieces = pieces(edges, snap);
        List<Edge> boundary = boundary(pieces, triangles, snap, probe);
        return chain(boundary, snap);
    }

    /**
     * Splits every edge at each crossing with another edge, and at the ends of a collinear overlap.
     *
     * @param edges  the edges; their cut lists are extended in place
     * @param epsilon how close to a parallel pair counts as parallel
     */
    private static void splitAtIntersections(List<Edge> edges, double epsilon) {
        int count = edges.size();
        Integer[] order = new Integer[count];
        for (int index = 0; index < count; index++) {
            order[index] = index;
        }
        // Sorted by the left edge of the bounding box, so the inner loop can stop as soon as the boxes cannot overlap any
        // more. That keeps a few hundred edges effectively linear instead of quadratic, without a spatial index to maintain.
        java.util.Arrays.sort(order, java.util.Comparator.comparingDouble(index -> edges.get(index).minX()));
        for (int first = 0; first < count; first++) {
            Edge a = edges.get(order[first]);
            for (int second = first + 1; second < count; second++) {
                Edge b = edges.get(order[second]);
                if (b.minX() > a.maxX() + epsilon) {
                    break;
                }
                if (b.maxX() < a.minX() - epsilon || b.maxY() < a.minY() - epsilon || b.minY() > a.maxY() + epsilon) {
                    continue;
                }
                intersect(a, b, epsilon);
            }
        }
    }

    /** Adds the cuts that the crossing (or overlap) of two edges requires. */
    private static void intersect(Edge a, Edge b, double epsilon) {
        double rx = a.x1 - a.x0;
        double ry = a.y1 - a.y0;
        double sx = b.x1 - b.x0;
        double sy = b.y1 - b.y0;
        double denominator = rx * sy - ry * sx;
        double qx = b.x0 - a.x0;
        double qy = b.y0 - a.y0;
        double scale = Math.max(a.length() * b.length(), 1.0E-12D);
        if (Math.abs(denominator) > epsilon * scale) {
            double t = (qx * sy - qy * sx) / denominator;
            double u = (qx * ry - qy * rx) / denominator;
            boolean onA = t > 0.0D && t < 1.0D;
            boolean onB = u > 0.0D && u < 1.0D;
            if (onA && u >= 0.0D && u <= 1.0D) {
                a.cut(t);
            }
            if (onB && t >= 0.0D && t <= 1.0D) {
                b.cut(u);
            }
            return;
        }
        // Parallel: only a collinear overlap needs splits, at the other edge's endpoints.
        double distance = Math.abs(qx * ry - qy * rx) / Math.max(a.length(), 1.0E-12D);
        if (distance > epsilon * 8.0D) {
            return;
        }
        double lengthSquared = rx * rx + ry * ry;
        if (lengthSquared > 0.0D) {
            double t0 = (qx * rx + qy * ry) / lengthSquared;
            double t1 = t0 + (sx * rx + sy * ry) / lengthSquared;
            if (t0 > 0.0D && t0 < 1.0D) {
                a.cut(t0);
            }
            if (t1 > 0.0D && t1 < 1.0D) {
                a.cut(t1);
            }
        }
        lengthSquared = sx * sx + sy * sy;
        if (lengthSquared > 0.0D) {
            double u0 = (-qx * sx - qy * sy) / lengthSquared;
            double u1 = u0 + (rx * sx + ry * sy) / lengthSquared;
            if (u0 > 0.0D && u0 < 1.0D) {
                b.cut(u0);
            }
            if (u1 > 0.0D && u1 < 1.0D) {
                b.cut(u1);
            }
        }
    }

    /**
     * @param loop a loop as flat {@code x, y}
     * @return whether the loop encloses the union, i.e. is counter-clockwise
     */
    public static boolean isOuter(double[] loop) {
        return signedArea(loop) > 0.0D;
    }

    /**
     * @param loop a loop as flat {@code x, y}
     * @return its signed area: positive counter-clockwise, negative clockwise
     */
    public static double signedArea(double[] loop) {
        if (loop == null || loop.length < 6) {
            return 0.0D;
        }
        double total = 0.0D;
        int count = loop.length / 2;
        for (int index = 0; index < count; index++) {
            double x0 = loop[index * 2];
            double y0 = loop[index * 2 + 1];
            double x1 = loop[((index + 1) % count) * 2];
            double y1 = loop[((index + 1) % count) * 2 + 1];
            total += x0 * y1 - x1 * y0;
        }
        return total * 0.5D;
    }

    /**
     * @param loops flat loops
     * @return the total area of the counter-clockwise loops, which is the opening's own area
     */
    public static double area(List<double[]> loops) {
        double total = 0.0D;
        for (double[] loop : loops) {
            double signed = signedArea(loop);
            if (signed > 0.0D) {
                total += signed;
            }
        }
        return total;
    }

    /**
     * Turns each edge into the sub-edges between its cuts, snapping the endpoints onto a fine grid.
     *
     * <p>The grid is not a resolution: at 1e-7 of the opening it only makes two pieces that meet at the same computed point
     * share one vertex, so the loops can be chained. The geometry itself keeps the model's own coordinates.</p>
     *
     * @param edges the edges with their cuts
     * @param snap  the snapping tolerance
     * @return the sub-edges
     */
    private static List<Edge> pieces(List<Edge> edges, double snap) {
        List<Edge> out = new ArrayList<>(edges.size() * 2);
        for (Edge edge : edges) {
            double length = edge.length();
            if (!(length > snap)) {
                continue;
            }
            double[] cuts = edge.sortedCuts();
            double previous = cuts[0];
            for (int index = 1; index < cuts.length; index++) {
                double cut = cuts[index];
                if (cut - previous < snap / length) {
                    continue;
                }
                out.add(piece(edge, previous, cut, snap));
                previous = cut;
            }
            if (previous < 1.0D - snap / length) {
                out.add(piece(edge, previous, 1.0D, snap));
            }
        }
        return out;
    }

    private static Edge piece(Edge edge, double from, double to, double snap) {
        double x0 = snap(edge.x0 + (edge.x1 - edge.x0) * from, snap);
        double y0 = snap(edge.y0 + (edge.y1 - edge.y0) * from, snap);
        double x1 = snap(edge.x0 + (edge.x1 - edge.x0) * to, snap);
        double y1 = snap(edge.y0 + (edge.y1 - edge.y0) * to, snap);
        return new Edge(x0, y0, x1, y1);
    }

    /** @return the value snapped onto the tolerance grid. */
    private static double snap(double value, double snap) {
        return Math.rint(value / snap) * snap;
    }

    /**
     * Keeps the sub-edges that separate the inside of the union from the outside, oriented with the inside on the left.
     *
     * @param pieces    the sub-edges
     * @param triangles the source triangles, for the inside/outside probe
     * @param snap      the vertex identity tolerance
     * @param probe     how far either side of an edge the probe points sit
     * @return the boundary pieces
     */
    private static List<Edge> boundary(List<Edge> pieces, List<ApertureProjection.Triangle> triangles, double snap,
                                       double probe) {
        List<Edge> out = new ArrayList<>(pieces.size());
        java.util.Set<Key> seen = new java.util.HashSet<>(pieces.size() * 2);
        for (Edge piece : pieces) {
            Key start = Key.of(piece.x0, piece.y0, snap);
            Key end = Key.of(piece.x1, piece.y1, snap);
            if (start.equals(end)) {
                continue;
            }
            // Unordered key: the shared edge of two adjacent triangles is the same piece seen twice, once per direction.
            Key key = start.compareTo(end) <= 0 ? start.pairWith(end) : end.pairWith(start);
            if (!seen.add(key)) {
                continue;
            }
            double dx = piece.x1 - piece.x0;
            double dy = piece.y1 - piece.y0;
            double length = Math.hypot(dx, dy);
            if (!(length > snap)) {
                continue;
            }
            // Left normal of the piece's direction: the inside is on the left when the piece is oriented as stored.
            double offsetX = -dy / length * probe;
            double offsetY = dx / length * probe;
            double midX = (piece.x0 + piece.x1) * 0.5D;
            double midY = (piece.y0 + piece.y1) * 0.5D;
            // The probe points are deliberately off the edge, so the containment test must not add a tolerance of its own:
            // its epsilon is compared against a cross product, which grows with the edge length, and on a finely segmented
            // circle that band is wider than the probe offset - every piece would then look "inside on both sides".
            boolean left = covered(triangles, midX + offsetX, midY + offsetY, 0.0D);
            boolean right = covered(triangles, midX - offsetX, midY - offsetY, 0.0D);
            if (left == right) {
                continue;
            }
            out.add(left ? piece : new Edge(piece.x1, piece.y1, piece.x0, piece.y0));
        }
        return out;
    }

    /** @return whether the point lies in the union of the triangles. */
    private static boolean covered(List<ApertureProjection.Triangle> triangles, double x, double y, double eps) {
        for (ApertureProjection.Triangle triangle : triangles) {
            if (triangle.contains(x, y, eps)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Walks the oriented pieces into closed loops, splitting where the boundary touches itself.
     *
     * <p>A walk can revisit a vertex - two components meeting at a corner, or a hole touching the outer edge. Emitting that
     * walk as one polygon would give a self-touching outline that no ear clipper can triangulate correctly, so the walk is
     * cut at each repeated vertex into simple loops; that is also what keeps two openings that share a corner two openings.</p>
     *
     * @param boundary the pieces, each with the inside on its left
     * @param snap     the vertex identity tolerance
     * @return the simple loops; an incomplete chain is discarded rather than emitted as an open polygon
     */
    private static List<double[]> chain(List<Edge> boundary, double snap) {
        Map<Key, List<Integer>> byStart = new java.util.HashMap<>(boundary.size() * 2);
        for (int index = 0; index < boundary.size(); index++) {
            Edge edge = boundary.get(index);
            byStart.computeIfAbsent(Key.of(edge.x0, edge.y0, snap), key -> new ArrayList<>(1)).add(index);
        }
        boolean[] used = new boolean[boundary.size()];
        List<double[]> loops = new ArrayList<>();
        for (int seed = 0; seed < boundary.size(); seed++) {
            if (used[seed]) {
                continue;
            }
            List<double[]> walk = new ArrayList<>();
            int current = seed;
            Key startKey = Key.of(boundary.get(seed).x0, boundary.get(seed).y0, snap);
            boolean closed = false;
            while (true) {
                used[current] = true;
                Edge edge = boundary.get(current);
                walk.add(new double[] {edge.x0, edge.y0});
                Key endKey = Key.of(edge.x1, edge.y1, snap);
                if (endKey.equals(startKey)) {
                    closed = true;
                    break;
                }
                List<Integer> candidates = byStart.get(endKey);
                if (candidates == null) {
                    break;
                }
                int next = -1;
                for (int candidate : candidates) {
                    if (!used[candidate]) {
                        next = candidate;
                        break;
                    }
                }
                if (next < 0) {
                    break;
                }
                current = next;
            }
            if (closed) {
                split(walk, snap, loops);
            }
        }
        return loops;
    }

    /**
     * Cuts a closed walk at every repeated vertex, so each result is a simple polygon.
     *
     * @param walk  the points of the closed walk, without its closing repeat
     * @param snap  the vertex identity tolerance
     * @param loops receives the simple loops, innermost first
     */
    private static void split(List<double[]> walk, double snap, List<double[]> loops) {
        List<double[]> open = new ArrayList<>(walk.size());
        Map<Key, Integer> position = new java.util.HashMap<>(walk.size() * 2);
        for (double[] point : walk) {
            Key key = Key.of(point[0], point[1], snap);
            Integer at = position.get(key);
            if (at == null) {
                position.put(key, open.size());
                open.add(point);
                continue;
            }
            List<double[]> cycle = new ArrayList<>(open.subList(at, open.size()));
            for (int index = open.size() - 1; index > at; index--) {
                position.remove(Key.of(open.get(index)[0], open.get(index)[1], snap));
            }
            open.subList(at + 1, open.size()).clear();
            emit(cycle, snap, loops);
        }
        emit(open, snap, loops);
    }

    /** @param points a closed loop's points; added when it encloses something. */
    private static void emit(List<double[]> points, double snap, List<double[]> loops) {
        if (points.size() < 3) {
            return;
        }
        double[] loop = new double[points.size() * 2];
        for (int index = 0; index < points.size(); index++) {
            loop[index * 2] = points.get(index)[0];
            loop[index * 2 + 1] = points.get(index)[1];
        }
        if (Math.abs(signedArea(loop)) > snap * snap) {
            loops.add(loop);
        }
    }

    /**
     * A snapped point, used only to identify shared vertices.
     *
     * @param x  the snapped {@code x}
     * @param y  the snapped {@code y}
     * @param x2 the second snapped {@code x}; only the de-duplication key uses it
     * @param y2 the second snapped {@code y}; only the de-duplication key uses it
     */
    private record Key(long x, long y, long x2, long y2) implements Comparable<Key> {

        static Key of(double x, double y, double snap) {
            return new Key(Math.round(x / snap), Math.round(y / snap), 0L, 0L);
        }

        /** @return an order-independent pairing of two endpoints, so a piece and its reverse share one key. */
        Key pairWith(Key other) {
            return new Key(x, y, other.x, other.y);
        }

        @Override
        public int compareTo(Key other) {
            int xOrder = Long.compare(x, other.x);
            return xOrder != 0 ? xOrder : Long.compare(y, other.y);
        }
    }

    /** One triangle edge, with the parameters at which it must be split. */
    static final class Edge {
        final double x0;
        final double y0;
        final double x1;
        final double y1;
        private double[] cuts = new double[] {0.0D, 1.0D};
        private int cutCount = 2;

        Edge(double x0, double y0, double x1, double y1) {
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
        }

        void cut(double parameter) {
            if (cutCount == cuts.length) {
                cuts = Arrays.copyOf(cuts, cutCount * 2);
            }
            cuts[cutCount++] = parameter;
        }

        double minX() {
            return Math.min(x0, x1);
        }

        double maxX() {
            return Math.max(x0, x1);
        }

        double minY() {
            return Math.min(y0, y1);
        }

        double maxY() {
            return Math.max(y0, y1);
        }

        double length() {
            return Math.hypot(x1 - x0, y1 - y0);
        }

        /** @return the cut parameters, sorted, without duplicates. */
        double[] sortedCuts() {
            double[] copy = Arrays.copyOf(cuts, cutCount);
            Arrays.sort(copy);
            return copy;
        }
    }
}
