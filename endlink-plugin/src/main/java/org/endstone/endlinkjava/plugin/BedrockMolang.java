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
 * {@code math.} functions, which take degrees as Molang's do. <b>Time is zero</b>: an animation that
 * sways or bobs with {@code query.life_time} is a pose at rest here, because a display is drawn once
 * rather than every frame. Anything else - a variable, another query, a string - is zero rather than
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
    private record Scope(Map<String, Number> properties, double bodyYaw) {
    }

    private interface Node {
        double value(Scope scope);
    }

    /** An expression's value, or {@code otherwise} when it cannot be read or is not finite. */
    static double evaluate(String expression, Map<String, Number> properties, double bodyYaw,
            double otherwise) {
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
        double value = node.value(new Scope(properties == null ? Map.of() : properties, bodyYaw));
        return Double.isFinite(value) ? value : otherwise;
    }

    /**
     * A display's translation, rotation and scale, from a rig's root animation.
     *
     * <p>Bedrock turns a bone about its pivot, clockwise-positive about x and y, so both are negated
     * into the right-handed turns a display's quaternion takes; the bone is turned about y, then x,
     * then z. The pivot is carried by the translation, since a display turns about its own origin,
     * which is the rig's.
     *
     * @param factor the scale the model is drawn at before any animation, which fits Java's bounds
     * @return {@code {translation xyz, rotation xyzw, scale xyz}}
     */
    static float[][] transform(EndlinkJavaContent.EntityTransform spec, Map<String, Number> values,
            double bodyYaw, float factor) {
        double rx = -evaluate(spec.rotation()[0], values, bodyYaw, 0);
        double ry = -evaluate(spec.rotation()[1], values, bodyYaw, 0);
        double rz = evaluate(spec.rotation()[2], values, bodyYaw, 0);
        double[] size = new double[3];
        for (int axis = 0; axis < 3; axis++) {
            size[axis] = Math.max(0, Math.min(16, evaluate(spec.size()[axis], values, bodyYaw, 1)));
        }
        // A point of the rig lands in the display's own frame at (x, y, -z): the model is written
        // mirrored in x and the renderer turns it half way round, which together flip z alone.
        double[] move = new double[3];
        for (int axis = 0; axis < 3; axis++) {
            move[axis] = Math.max(-256, Math.min(256, evaluate(spec.position()[axis], values, bodyYaw, 0)))
                    / 16.0;
        }
        move[2] = -move[2];
        double[] turn = multiply(multiply(axis(0, 1, 0, ry), axis(1, 0, 0, rx)), axis(0, 0, 1, rz));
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
                // life_time, anim_time and every other query or variable: at rest.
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
