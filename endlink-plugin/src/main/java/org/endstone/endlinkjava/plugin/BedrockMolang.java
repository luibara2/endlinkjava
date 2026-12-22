/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Just enough Molang to say how a rig's own animation places it as a whole.
 *
 * <p>A backend's resource pack turns, lifts and sizes an entity's root bone by expressions over the
 * entity's properties - a logo tilted back by its style, an animal grown by its scale, a sign turned
 * to hold still in the world by cancelling the body's own yaw. The converter carries those
 * expressions across verbatim; this evaluates them against the values an entity actually carries.
 *
 * <p>What is understood: numbers, {@code q.property('name')}, {@code query.body_y_rotation},
 * arithmetic, comparison, {@code &&}, {@code ||}, {@code !}, the ternary, and the common
 * {@code math.} functions, which take degrees as Molang's do. {@code query.life_time} and
 * {@code query.anim_time} are the seconds the caller gives, zero for a pose at rest. Anything else - a variable, another query, a string - is zero rather than
 * an error: this is presentation, and an expression it half understands must not stop a join.
 */
final class BedrockMolang {
    private static final int MAX_LENGTH = 4096;
    private static final int MAX_DEPTH = 64;
    private static final int MAX_CACHED = 4096;
    private static final Map<String, Node> PARSED = new ConcurrentHashMap<>();

    private BedrockMolang() {
    }

    /** What an expression is evaluated against. */
    private record Scope(Map<String, Number> properties, double bodyYaw, double seconds) {
    }

    private interface Node {
        double value(Scope scope);
    }

    /** An expression's value, or {@code otherwise} when it cannot be read or is not finite. */
    static double evaluate(String expression, Map<String, Number> properties, double bodyYaw,
            double otherwise) {
        return evaluate(expression, properties, bodyYaw, 0, otherwise);
    }

    static boolean moves(EndlinkJavaContent.EntityTransform spec) {
        return timed(spec.rotation()) || timed(spec.position()) || timed(spec.size());
    }

    static boolean moves(EndlinkJavaContent.Rig rig, String limb) {
        String at = limb;
        for (int depth = 0; at != null && depth < MAX_DEPTH; depth++) {
            EndlinkJavaContent.RigBone bone = rig.bones().get(at);
            if (bone == null) {
                return false;
            }
            if (timed(bone.rotation()) || timed(bone.position()) || timed(bone.size())) {
                return true;
            }
            at = bone.parent();
        }
        return false;
    }

    private static boolean timed(String[] expressions) {
        for (String expression : expressions) {
            if (expression != null && (expression.contains("life_time") || expression.contains("anim_time"))) {
                return true;
            }
        }
        return false;
    }

    static double evaluate(String expression, Map<String, Number> properties, double bodyYaw,
            double seconds, double otherwise) {
        if (expression == null || expression.isBlank() || expression.length() > MAX_LENGTH) {
            return otherwise;
        }
        Node node = PARSED.get(expression);
        if (node == null) {
            try {
                node = new Parser(expression).parse();
            } catch (RuntimeException exception) {
                node = scope -> Double.NaN;
            }
            if (PARSED.size() < MAX_CACHED) {
                PARSED.put(expression, node);
            }
        }
        double value = node.value(new Scope(properties == null ? Map.of() : properties, bodyYaw, seconds));
        return Double.isFinite(value) ? value : otherwise;
    }

    /**
     * A display's translation, rotation and scale, from a rig's root animation.
     *
     * <p>Bedrock turns a bone about its pivot clockwise about x and y and anticlockwise about z in its
     * own frame; the display's frame mirrors z, which makes all three plain right-handed turns there,
     * applied about x, then y, then z - exactly as {@link #rigTransform} turns a limb. The pivot is
     * carried by the translation, since a display turns about its own origin, which is the rig's.
     *
     * @param factor the scale the model is drawn at before any animation, which fits Java's bounds
     * @return {@code {translation xyz, rotation xyzw, scale xyz}}
     */
    static float[][] transform(EndlinkJavaContent.EntityTransform spec, Map<String, Number> values,
            double bodyYaw, float factor) {
        return transform(spec, values, bodyYaw, factor, 0);
    }

    static float[][] transform(EndlinkJavaContent.EntityTransform spec, Map<String, Number> values,
            double bodyYaw, float factor, double seconds) {
        double rx = evaluate(spec.rotation()[0], values, bodyYaw, seconds, 0);
        double ry = evaluate(spec.rotation()[1], values, bodyYaw, seconds, 0);
        double rz = evaluate(spec.rotation()[2], values, bodyYaw, seconds, 0);
        double[] size = new double[3];
        for (int axis = 0; axis < 3; axis++) {
            size[axis] = Math.max(0, Math.min(16, evaluate(spec.size()[axis], values, bodyYaw, seconds, 1)));
        }
        // A point of the rig lands in the display's own frame at (x, y, -z): the model is written
        // mirrored in x and the renderer turns it half way round, which together flip z alone.
        double[] move = new double[3];
        for (int axis = 0; axis < 3; axis++) {
            move[axis] = Math.max(-256, Math.min(256, evaluate(spec.position()[axis], values, bodyYaw, seconds, 0)))
                    / 16.0;
        }
        move[2] = -move[2];
        double[] turn = multiply(multiply(axis(0, 0, 1, rz), axis(0, 1, 0, ry)), axis(1, 0, 0, rx));
        double[] pivot = {spec.pivot()[0] / 16.0, spec.pivot()[1] / 16.0, -spec.pivot()[2] / 16.0};
        double[] turnedPivot = rotate(turn,
                new double[] {pivot[0] * size[0], pivot[1] * size[1], pivot[2] * size[2]});
        float[] translation = new float[3];
        for (int axis = 0; axis < 3; axis++) {
            translation[axis] = (float) (pivot[axis] - turnedPivot[axis] + move[axis]);
        }
        return new float[][] {
                translation,
                {(float) turn[0], (float) turn[1], (float) turn[2], (float) turn[3]},
                {(float) (factor * size[0]), (float) (factor * size[1]), (float) (factor * size[2])}};
    }

    /**
     * One limb of a rig, carried down its limb tree: a display's translation, rotation and scale.
     *
     * <p>Each limb turns, moves and sizes about its own pivot, and whatever it hangs from carries it
     * along, as Bedrock draws a bone. A point of the rig lands in the display's own frame at
     * {@code (x, y, -z)}; Bedrock turns clockwise about x and y and anticlockwise about z in its own
     * frame, and that mirror makes all three plain right-handed turns in the display's, applied
     * about x, then y, then z. The rest turn the geometry gives a bone adds to its animation's.
     *
     * <p>Sizes that differ by axis under a turned child are not a turn and a size any more; the
     * nearest turn and the size along each axis are what a display can take, and are what is sent.
     *
     * @return {@code {translation xyz, rotation xyzw, scale xyz}}, or null for a limb the rig lacks
     */
    static float[][] rigTransform(EndlinkJavaContent.Rig rig, String limb, Map<String, Number> values,
            double bodyYaw, float factor) {
        return rigTransform(rig, limb, values, bodyYaw, factor, 0);
    }

    static float[][] rigTransform(EndlinkJavaContent.Rig rig, String limb, Map<String, Number> values,
            double bodyYaw, float factor, double seconds) {
        List<EndlinkJavaContent.RigBone> chain = new ArrayList<>();
        String at = limb;
        while (at != null && chain.size() < MAX_DEPTH) {
            EndlinkJavaContent.RigBone bone = rig.bones().get(at);
            if (bone == null) {
                break;
            }
            chain.add(bone);
            at = bone.parent();
        }
        if (chain.isEmpty()) {
            return null;
        }
        double[] matrix = {1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0};
        for (int index = chain.size() - 1; index >= 0; index--) {
            matrix = compose(matrix, local(chain.get(index), values, bodyYaw, seconds));
        }
        double[] scale = new double[3];
        double[][] columns = new double[3][];
        for (int axis = 0; axis < 3; axis++) {
            double[] column = {matrix[axis], matrix[3 + axis], matrix[6 + axis]};
            scale[axis] = Math.sqrt(column[0] * column[0] + column[1] * column[1] + column[2] * column[2]);
            columns[axis] = column;
        }
        double[] turn = scale[0] < 1e-6 || scale[1] < 1e-6 || scale[2] < 1e-6
                ? new double[] {0, 0, 0, 1}
                : quaternion(orthonormal(columns));
        return new float[][] {
                {(float) matrix[9], (float) matrix[10], (float) matrix[11]},
                {(float) turn[0], (float) turn[1], (float) turn[2], (float) turn[3]},
                {(float) (factor * scale[0]), (float) (factor * scale[1]), (float) (factor * scale[2])}};
    }

    /** One limb's own turn, move and size about its pivot, in the display's frame. */
    private static double[] local(EndlinkJavaContent.RigBone bone, Map<String, Number> values,
            double bodyYaw, double seconds) {
        double rx = bone.rest()[0] + evaluate(bone.rotation()[0], values, bodyYaw, seconds, 0);
        double ry = bone.rest()[1] + evaluate(bone.rotation()[1], values, bodyYaw, seconds, 0);
        double rz = bone.rest()[2] + evaluate(bone.rotation()[2], values, bodyYaw, seconds, 0);
        double[] turn = rotation(multiply(multiply(axis(0, 0, 1, rz), axis(0, 1, 0, ry)),
                axis(1, 0, 0, rx)));
        double[] size = new double[3];
        double[] move = new double[3];
        for (int index = 0; index < 3; index++) {
            size[index] = Math.max(0, Math.min(16, evaluate(bone.size()[index], values, bodyYaw, seconds, 1)));
            move[index] = Math.max(-256, Math.min(256,
                    evaluate(bone.position()[index], values, bodyYaw, seconds, 0))) / 16.0;
        }
        move[2] = -move[2];
        double[] pivot = {bone.pivot()[0] / 16.0, bone.pivot()[1] / 16.0, -bone.pivot()[2] / 16.0};
        double[] matrix = new double[12];
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                matrix[row * 3 + column] = turn[row * 3 + column] * size[column];
            }
        }
        for (int row = 0; row < 3; row++) {
            matrix[9 + row] = pivot[row] + move[row] - (matrix[row * 3] * pivot[0]
                    + matrix[row * 3 + 1] * pivot[1] + matrix[row * 3 + 2] * pivot[2]);
        }
        return matrix;
    }

    /** {@code a} after {@code b}: a 3x3 matrix, row by row, then a translation. */
    private static double[] compose(double[] a, double[] b) {
        double[] out = new double[12];
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                out[row * 3 + column] = a[row * 3] * b[column] + a[row * 3 + 1] * b[3 + column]
                        + a[row * 3 + 2] * b[6 + column];
            }
            out[9 + row] = a[row * 3] * b[9] + a[row * 3 + 1] * b[10] + a[row * 3 + 2] * b[11]
                    + a[9 + row];
        }
        return out;
    }

    /** A unit quaternion as a 3x3 matrix, row by row. */
    private static double[] rotation(double[] q) {
        double x = q[0];
        double y = q[1];
        double z = q[2];
        double w = q[3];
        return new double[] {
                1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w),
                2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w),
                2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)};
    }

    /** Three columns made unit and square to one another, as a 3x3 matrix row by row. */
    private static double[] orthonormal(double[][] columns) {
        double[] x = normal(columns[0]);
        double[] y = columns[1].clone();
        double along = x[0] * y[0] + x[1] * y[1] + x[2] * y[2];
        for (int index = 0; index < 3; index++) {
            y[index] -= along * x[index];
        }
        y = normal(y);
        double[] z = {x[1] * y[2] - x[2] * y[1], x[2] * y[0] - x[0] * y[2], x[0] * y[1] - x[1] * y[0]};
        return new double[] {x[0], y[0], z[0], x[1], y[1], z[1], x[2], y[2], z[2]};
    }

    private static double[] normal(double[] vector) {
        double length = Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2]);
        return length < 1e-9 ? new double[] {0, 0, 0}
                : new double[] {vector[0] / length, vector[1] / length, vector[2] / length};
    }

    /** A rotation matrix, row by row, as a unit quaternion. */
    private static double[] quaternion(double[] m) {
        double trace = m[0] + m[4] + m[8];
        double x;
        double y;
        double z;
        double w;
        if (trace > 0) {
            double s = Math.sqrt(trace + 1) * 2;
            w = s / 4;
            x = (m[7] - m[5]) / s;
            y = (m[2] - m[6]) / s;
            z = (m[3] - m[1]) / s;
        } else if (m[0] > m[4] && m[0] > m[8]) {
            double s = Math.sqrt(1 + m[0] - m[4] - m[8]) * 2;
            w = (m[7] - m[5]) / s;
            x = s / 4;
            y = (m[1] + m[3]) / s;
            z = (m[2] + m[6]) / s;
        } else if (m[4] > m[8]) {
            double s = Math.sqrt(1 + m[4] - m[0] - m[8]) * 2;
            w = (m[2] - m[6]) / s;
            x = (m[1] + m[3]) / s;
            y = s / 4;
            z = (m[5] + m[7]) / s;
        } else {
            double s = Math.sqrt(1 + m[8] - m[0] - m[4]) * 2;
            w = (m[3] - m[1]) / s;
            x = (m[2] + m[6]) / s;
            y = (m[5] + m[7]) / s;
            z = s / 4;
        }
        double length = Math.sqrt(x * x + y * y + z * z + w * w);
        return length < 1e-9 ? new double[] {0, 0, 0, 1}
                : new double[] {x / length, y / length, z / length, w / length};
    }

    private static double[] axis(double x, double y, double z, double degrees) {
        double half = Math.toRadians(degrees) / 2;
        double sin = Math.sin(half);
        return new double[] {x * sin, y * sin, z * sin, Math.cos(half)};
    }

    private static double[] multiply(double[] a, double[] b) {
        return new double[] {
                a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1],
                a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0],
                a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3],
                a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2]};
    }

    private static double[] rotate(double[] q, double[] v) {
        double[] p = multiply(multiply(q, new double[] {v[0], v[1], v[2], 0}),
                new double[] {-q[0], -q[1], -q[2], q[3]});
        return new double[] {p[0], p[1], p[2]};
    }

    // -- parsing ----------------------------------------------------------------------------------

    private static final class Parser {
        private final List<String> tokens;
        private int at;
        private int depth;

        Parser(String text) {
            this.tokens = tokenize(text);
        }

        Node parse() {
            Node node = ternary();
            if (at != tokens.size()) {
                throw new IllegalArgumentException("trailing " + tokens.get(at));
            }
            return node;
        }

        private Node ternary() {
            if (++depth > MAX_DEPTH) {
                throw new IllegalArgumentException("too deep");
            }
            Node condition = or();
            if (accept("?")) {
                Node yes = ternary();
                expect(":");
                Node no = ternary();
                depth--;
                return scope -> condition.value(scope) != 0 ? yes.value(scope) : no.value(scope);
            }
            depth--;
            return condition;
        }

        private Node or() {
            Node left = and();
            while (accept("||")) {
                Node first = left;
                Node right = and();
                left = scope -> first.value(scope) != 0 || right.value(scope) != 0 ? 1 : 0;
            }
            return left;
        }

        private Node and() {
            Node left = comparison();
            while (accept("&&")) {
                Node first = left;
                Node right = comparison();
                left = scope -> first.value(scope) != 0 && right.value(scope) != 0 ? 1 : 0;
            }
            return left;
        }

        private Node comparison() {
            Node left = sum();
            for (String operator : new String[] {"==", "!=", "<=", ">=", "<", ">"}) {
                if (accept(operator)) {
                    Node first = left;
                    Node right = sum();
                    return switch (operator) {
                        case "==" -> scope -> first.value(scope) == right.value(scope) ? 1 : 0;
                        case "!=" -> scope -> first.value(scope) != right.value(scope) ? 1 : 0;
                        case "<=" -> scope -> first.value(scope) <= right.value(scope) ? 1 : 0;
                        case ">=" -> scope -> first.value(scope) >= right.value(scope) ? 1 : 0;
                        case "<" -> scope -> first.value(scope) < right.value(scope) ? 1 : 0;
                        default -> scope -> first.value(scope) > right.value(scope) ? 1 : 0;
                    };
                }
            }
            return left;
        }

        private Node sum() {
            Node left = product();
            while (true) {
                if (accept("+")) {
                    Node first = left;
                    Node right = product();
                    left = scope -> first.value(scope) + right.value(scope);
                } else if (accept("-")) {
                    Node first = left;
                    Node right = product();
                    left = scope -> first.value(scope) - right.value(scope);
                } else {
                    return left;
                }
            }
        }

        private Node product() {
            Node left = unary();
            while (true) {
                if (accept("*")) {
                    Node first = left;
                    Node right = unary();
                    left = scope -> first.value(scope) * right.value(scope);
                } else if (accept("/")) {
                    Node first = left;
                    Node right = unary();
                    left = scope -> {
                        double divisor = right.value(scope);
                        return divisor == 0 ? 0 : first.value(scope) / divisor;
                    };
                } else {
                    return left;
                }
            }
        }

        private Node unary() {
            if (accept("-")) {
                Node operand = unary();
                return scope -> -operand.value(scope);
            }
            if (accept("!")) {
                Node operand = unary();
                return scope -> operand.value(scope) == 0 ? 1 : 0;
            }
            return primary();
        }

        private Node primary() {
            if (at >= tokens.size()) {
                throw new IllegalArgumentException("unexpected end");
            }
            String token = tokens.get(at++);
            if (token.equals("(")) {
                Node inner = ternary();
                expect(")");
                return inner;
            }
            if (token.startsWith("'")) {
                // A string is only ever compared with an enum, which the converter already turned
                // into a number; one left over matches nothing.
                return scope -> Double.NaN;
            }
            char first = token.charAt(0);
            if (Character.isDigit(first) || first == '.') {
                double number = Double.parseDouble(token.endsWith("f") ? token.substring(0, token.length() - 1) : token);
                return scope -> number;
            }
            String name = token.toLowerCase(Locale.ROOT);
            List<Node> arguments = new ArrayList<>();
            String property = null;
            if (accept("(")) {
                if (at < tokens.size() && tokens.get(at).startsWith("'")) {
                    String quoted = tokens.get(at);
                    property = quoted.substring(1, quoted.length() - 1);
                }
                if (!accept(")")) {
                    do {
                        arguments.add(ternary());
                    } while (accept(","));
                    expect(")");
                }
            }
            return call(name, arguments, property);
        }

        private static Node call(String name, List<Node> arguments, String property) {
            String bare = name.startsWith("query.") ? name.substring(6)
                    : name.startsWith("q.") ? name.substring(2)
                    : name;
            if (bare.equals("property") && property != null) {
                String key = property;
                return scope -> {
                    Number value = scope.properties().get(key);
                    return value == null ? 0 : value.doubleValue();
                };
            }
            if (bare.equals("body_y_rotation")) {
                return Scope::bodyYaw;
            }
            if (bare.equals("life_time") || bare.equals("anim_time")) {
                return Scope::seconds;
            }
            Node a = arguments.isEmpty() ? scope -> 0 : arguments.get(0);
            Node b = arguments.size() < 2 ? scope -> 0 : arguments.get(1);
            Node c = arguments.size() < 3 ? scope -> 0 : arguments.get(2);
            return switch (name) {
                case "math.sin" -> scope -> Math.sin(Math.toRadians(a.value(scope)));
                case "math.cos" -> scope -> Math.cos(Math.toRadians(a.value(scope)));
                case "math.abs" -> scope -> Math.abs(a.value(scope));
                case "math.floor" -> scope -> Math.floor(a.value(scope));
                case "math.ceil" -> scope -> Math.ceil(a.value(scope));
                case "math.round" -> scope -> Math.round(a.value(scope));
                case "math.trunc" -> scope -> (double) (long) a.value(scope);
                case "math.sqrt" -> scope -> Math.sqrt(Math.max(0, a.value(scope)));
                case "math.min" -> scope -> Math.min(a.value(scope), b.value(scope));
                case "math.max" -> scope -> Math.max(a.value(scope), b.value(scope));
                case "math.pow" -> scope -> Math.pow(a.value(scope), b.value(scope));
                case "math.mod" -> scope -> {
                    double divisor = b.value(scope);
                    return divisor == 0 ? 0 : a.value(scope) % divisor;
                };
                case "math.clamp" -> scope -> Math.max(b.value(scope), Math.min(c.value(scope), a.value(scope)));
                case "math.lerp" -> scope -> a.value(scope) + (b.value(scope) - a.value(scope)) * c.value(scope);
                case "math.pi" -> scope -> Math.PI;
                case "true" -> scope -> 1;
                case "false" -> scope -> 0;
                // Every other query or variable: at rest.
                default -> scope -> 0;
            };
        }

        private boolean accept(String token) {
            if (at < tokens.size() && tokens.get(at).equals(token)) {
                at++;
                return true;
            }
            return false;
        }

        private void expect(String token) {
            if (!accept(token)) {
                throw new IllegalArgumentException("expected " + token);
            }
        }

        private static List<String> tokenize(String text) {
            List<String> tokens = new ArrayList<>();
            int index = 0;
            while (index < text.length()) {
                char character = text.charAt(index);
                if (Character.isWhitespace(character)) {
                    index++;
                } else if (character == '\'') {
                    int end = text.indexOf('\'', index + 1);
                    if (end < 0) {
                        throw new IllegalArgumentException("unterminated string");
                    }
                    tokens.add(text.substring(index, end + 1));
                    index = end + 1;
                } else if (Character.isDigit(character) || (character == '.'
                        && index + 1 < text.length() && Character.isDigit(text.charAt(index + 1)))) {
                    int end = index;
                    while (end < text.length() && (Character.isDigit(text.charAt(end))
                            || text.charAt(end) == '.' || text.charAt(end) == 'f')) {
                        end++;
                    }
                    tokens.add(text.substring(index, end));
                    index = end;
                } else if (Character.isLetter(character) || character == '_') {
                    int end = index;
                    while (end < text.length() && (Character.isLetterOrDigit(text.charAt(end))
                            || text.charAt(end) == '_' || text.charAt(end) == '.')) {
                        end++;
                    }
                    tokens.add(text.substring(index, end));
                    index = end;
                } else {
                    String two = index + 1 < text.length() ? text.substring(index, index + 2) : "";
                    if (two.equals("==") || two.equals("!=") || two.equals("<=") || two.equals(">=")
                            || two.equals("&&") || two.equals("||")) {
                        tokens.add(two);
                        index += 2;
                    } else {
                        tokens.add(String.valueOf(character));
                        index++;
                    }
                }
                if (tokens.size() > MAX_LENGTH) {
                    throw new IllegalArgumentException("too long");
                }
            }
            return tokens;
        }
    }
}
