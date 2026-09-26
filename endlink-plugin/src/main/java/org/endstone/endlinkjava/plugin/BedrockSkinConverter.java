/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * A Bedrock player's skin as the 64x64 skin a Java player model is drawn with.
 *
 * <p>A Bedrock skin is pixels and, often, a geometry of its own: a persona, or a bought item that
 * adds a hat, wings or hair, carries a model whose cubes say where on its texture each face is. A
 * Java player is always the one fixed model, so only its parts cross: the head and hat, the body and
 * jacket, the arms and sleeves, the legs and trousers. Each is found by its bone name in the Bedrock
 * geometry and its faces are copied from wherever that geometry put them into where Java expects
 * them, scaled when the texture is larger. Everything else the geometry has is left behind.
 *
 * <p>A skin with no geometry of its own is already in Java's layout - the classic layout is the one
 * both editions inherited - and only needs its size put right.
 *
 * <p><b>A persona skin does not convert</b>, and is answered empty. Its geometry names the bones
 * with no cubes on the head, body or limbs, and its texture holds only the pieces worn over them:
 * the face, the skin and the body are assembled by the Bedrock client from persona pieces it
 * downloads itself, and nothing on the wire carries them. Signing what is there would draw a black
 * silhouette, so the caller falls back to a skin someone else has already rendered.
 */
final class BedrockSkinConverter {
    /** The converted skin: 64x64 ARGB, and whether its arms are the three-pixel ones. */
    record JavaSkin(int[] argb, boolean slim) {
        byte[] png() throws IOException {
            BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
            image.setRGB(0, 0, SIZE, SIZE, argb, 0, SIZE);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        }
    }

    static final int SIZE = 64;
    /** The largest skin texture read, which is well past anything a client sends. */
    private static final int MAX_DIMENSION = 1024;

    /** One part of the Java model: the bone names it answers to, where it goes and how big it is. */
    private record Part(List<String> bones, int u, int v, int w, int h, int d, boolean arm) {
    }

    private static final List<Part> PARTS = List.of(
            new Part(List.of("head"), 0, 0, 8, 8, 8, false),
            new Part(List.of("hat", "headwear"), 32, 0, 8, 8, 8, false),
            new Part(List.of("body"), 16, 16, 8, 12, 4, false),
            new Part(List.of("jacket"), 16, 32, 8, 12, 4, false),
            new Part(List.of("rightarm"), 40, 16, 4, 12, 4, true),
            new Part(List.of("rightsleeve"), 40, 32, 4, 12, 4, true),
            new Part(List.of("leftarm"), 32, 48, 4, 12, 4, true),
            new Part(List.of("leftsleeve"), 48, 48, 4, 12, 4, true),
            new Part(List.of("rightleg"), 0, 16, 4, 12, 4, false),
            new Part(List.of("rightpants"), 0, 32, 4, 12, 4, false),
            new Part(List.of("leftleg"), 16, 48, 4, 12, 4, false),
            new Part(List.of("leftpants"), 0, 48, 4, 12, 4, false));

    private static final List<String> FACES = List.of("north", "east", "south", "west", "up", "down");

    private BedrockSkinConverter() {
    }

    /**
     * Converts one skin, or answers empty for one that cannot be made into a Java skin.
     *
     * @param rgba          straight RGBA, as client data and the player list carry it
     * @param resourcePatch the skin's resource patch, naming the geometry it is drawn with
     * @param geometryData  the skin's own geometry JSON, or blank for a built-in one
     * @param armSize       Bedrock's {@code wide} or {@code slim}, when it says
     */
    static Optional<JavaSkin> convert(int width, int height, byte[] rgba, String resourcePatch,
                                      String geometryData, String armSize) {
        if (rgba == null || width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION
                || rgba.length != width * height * 4) {
            return Optional.empty();
        }
        int[] source = new int[width * height];
        for (int index = 0; index < source.length; index++) {
            source[index] = (rgba[index * 4 + 3] & 0xFF) << 24 | (rgba[index * 4] & 0xFF) << 16
                    | (rgba[index * 4 + 1] & 0xFF) << 8 | (rgba[index * 4 + 2] & 0xFF);
        }
        String geometryName = geometryName(resourcePatch);
        boolean slim = "slim".equalsIgnoreCase(armSize)
                || (geometryName != null && geometryName.toLowerCase(Locale.ROOT).contains("slim"));

        Map<String, Object> geometry = findGeometry(geometryData, geometryName);
        if (geometry != null) {
            return flatten(geometry, source, width, height, slim);
        }
        return standardLayout(source, width, height, slim);
    }

    /** A skin already in the classic layout, brought to 64x64. */
    private static Optional<JavaSkin> standardLayout(int[] source, int width, int height, boolean slim) {
        int scale = width / SIZE;
        if (scale < 1 || width % SIZE != 0 || (height != width && height * 2 != width)) {
            return Optional.empty();
        }
        int[] argb = new int[SIZE * SIZE];
        int rows = height / scale;
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < SIZE; x++) {
                argb[y * SIZE + x] = source[(y * scale) * width + x * scale];
            }
        }
        if (rows == SIZE / 2) {
            JavaSkinPixels.expandLegacy(argb);
        }
        JavaSkinPixels.makeOpaqueWhereJavaDoes(argb);
        return Optional.of(new JavaSkin(argb, slim));
    }

    /** Copies the parts of a custom geometry the Java model has into their Java places. */
    @SuppressWarnings("unchecked")
    private static Optional<JavaSkin> flatten(Map<String, Object> geometry, int[] source, int width,
                                              int height, boolean slimHint) {
        double textureWidth = number(geometry.get("texture_width"), number(geometry.get("texturewidth"), SIZE));
        double textureHeight = number(geometry.get("texture_height"), number(geometry.get("textureheight"), SIZE));
        double scaleX = width / textureWidth;
        double scaleY = height / textureHeight;
        Map<String, Map<String, Object>> bones = new java.util.HashMap<>();
        if (geometry.get("bones") instanceof List<?> list) {
            for (Object bone : list) {
                if (bone instanceof Map<?, ?> map && map.get("name") instanceof String name) {
                    bones.putIfAbsent(name.toLowerCase(Locale.ROOT), (Map<String, Object>) map);
                }
            }
        }
        if (!bones.containsKey("head") || !bones.containsKey("body")) {
            return Optional.empty();
        }
        boolean slim = slimHint;
        Map<String, Object> rightArm = bestCube(bones.get("rightarm"), 4, 12, 4);
        if (rightArm != null && size(rightArm)[0] == 3) {
            slim = true;
        }
        int[] argb = new int[SIZE * SIZE];
        java.util.Set<String> drawn = new java.util.HashSet<>();
        for (Part part : PARTS) {
            Map<String, Object> bone = null;
            for (String name : part.bones()) {
                bone = bones.get(name);
                if (bone != null) {
                    break;
                }
            }
            int w = part.arm() && slim ? 3 : part.w();
            Map<String, Object> cube = bestCube(bone, w, part.h(), part.d());
            if (cube == null) {
                continue;
            }
            drawn.add(part.bones().get(0));
            boolean mirror = Boolean.TRUE.equals(cube.get("mirror"))
                    || (bone != null && Boolean.TRUE.equals(bone.get("mirror")));
            for (String face : FACES) {
                double[] from = faceRegion(cube, mirror ? opposite(face) : face);
                if (from == null) {
                    continue;
                }
                int[] to = boxFace(part.u(), part.v(), w, part.h(), part.d(), face);
                copy(source, width, height, from[0] * scaleX, from[1] * scaleY, from[2] * scaleX,
                        from[3] * scaleY, argb, to, mirror);
            }
        }
        if (!drawn.contains("head") || !drawn.contains("body")) {
            // A persona, or anything else whose body is not in the geometry: see the class comment.
            return Optional.empty();
        }
        JavaSkinPixels.makeOpaqueWhereJavaDoes(argb);
        return Optional.of(new JavaSkin(argb, slim));
    }

    /** The cube of a bone closest in size to what the Java part expects. */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> bestCube(Map<String, Object> bone, int w, int h, int d) {
        if (bone == null || !(bone.get("cubes") instanceof List<?> cubes)) {
            return null;
        }
        Map<String, Object> best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Object cube : cubes) {
            if (!(cube instanceof Map<?, ?> map) || map.get("uv") == null) {
                continue;
            }
            double[] size = size((Map<String, Object>) map);
            double distance = Math.abs(size[0] - w) + Math.abs(size[1] - h) + Math.abs(size[2] - d);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = (Map<String, Object>) map;
            }
        }
        return best;
    }

    private static double[] size(Map<String, Object> cube) {
        if (cube.get("size") instanceof List<?> size && size.size() == 3) {
            return new double[] {number(size.get(0), 0), number(size.get(1), 0), number(size.get(2), 0)};
        }
        return new double[] {0, 0, 0};
    }

    /** Where one face of a cube is on its texture, as {x, y, w, h} in texture units; w or h may be negative. */
    private static double[] faceRegion(Map<String, Object> cube, String face) {
        Object uv = cube.get("uv");
        if (uv instanceof List<?> origin && origin.size() == 2) {
            double[] size = size(cube);
            int[] box = boxFace(0, 0, (int) Math.floor(size[0]), (int) Math.floor(size[1]),
                    (int) Math.floor(size[2]), face);
            double u = number(origin.get(0), 0);
            double v = number(origin.get(1), 0);
            return new double[] {u + box[0], v + box[1], box[2], box[3]};
        }
        if (uv instanceof Map<?, ?> faces && faces.get(face) instanceof Map<?, ?> entry
                && entry.get("uv") instanceof List<?> at && at.size() == 2
                && entry.get("uv_size") instanceof List<?> extent && extent.size() == 2) {
            return new double[] {number(at.get(0), 0), number(at.get(1), 0),
                    number(extent.get(0), 0), number(extent.get(1), 0)};
        }
        return null;
    }

    /** One face of a box-UV layout at (u, v) for a cube of w x h x d, as {x, y, w, h}. */
    private static int[] boxFace(int u, int v, int w, int h, int d, String face) {
        return switch (face) {
            case "up" -> new int[] {u + d, v, w, d};
            case "down" -> new int[] {u + d + w, v, w, d};
            case "east" -> new int[] {u, v + d, d, h};
            case "north" -> new int[] {u + d, v + d, w, h};
            case "west" -> new int[] {u + d + w, v + d, d, h};
            case "south" -> new int[] {u + d + w + d, v + d, w, h};
            default -> throw new IllegalArgumentException(face);
        };
    }

    private static String opposite(String face) {
        return switch (face) {
            case "east" -> "west";
            case "west" -> "east";
            default -> face;
        };
    }

    /** Scales one source rectangle onto one destination face, flipped as the source asks. */
    private static void copy(int[] source, int width, int height, double sx, double sy, double sw, double sh,
                             int[] argb, int[] to, boolean mirror) {
        if (sw == 0 || sh == 0 || to[2] <= 0 || to[3] <= 0) {
            return;
        }
        for (int y = 0; y < to[3]; y++) {
            for (int x = 0; x < to[2]; x++) {
                double fx = (x + 0.5) / to[2];
                double fy = (y + 0.5) / to[3];
                if (mirror) {
                    fx = 1 - fx;
                }
                int px = (int) Math.floor(sx + fx * sw);
                int py = (int) Math.floor(sy + fy * sh);
                if (px < 0 || py < 0 || px >= width || py >= height) {
                    continue;
                }
                int dx = to[0] + x;
                int dy = to[1] + y;
                if (dx < SIZE && dy < SIZE) {
                    argb[dy * SIZE + dx] = source[py * width + px];
                }
            }
        }
    }

    /** The geometry the resource patch names, from either geometry format, or null. */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> findGeometry(String geometryData, String name) {
        if (geometryData == null || geometryData.isBlank() || name == null) {
            return null;
        }
        Object root;
        try {
            root = BedrockForms.parseJson(geometryData);
        } catch (RuntimeException malformed) {
            return null;
        }
        if (!(root instanceof Map<?, ?> document)) {
            return null;
        }
        if (document.get("minecraft:geometry") instanceof List<?> list) {
            Map<String, Object> only = null;
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> geometry
                        && geometry.get("description") instanceof Map<?, ?> description) {
                    Map<String, Object> flat = new java.util.HashMap<>((Map<String, Object>) geometry);
                    flat.putAll((Map<String, Object>) description);
                    if (name.equals(description.get("identifier"))) {
                        return flat;
                    }
                    only = list.size() == 1 ? flat : null;
                }
            }
            return only;
        }
        for (Map.Entry<?, ?> entry : document.entrySet()) {
            if (entry.getKey() instanceof String key && entry.getValue() instanceof Map<?, ?> geometry
                    && (key.equals(name) || key.startsWith(name + ":"))) {
                return (Map<String, Object>) geometry;
            }
        }
        return null;
    }

    /** {@code geometry.default} of a resource patch, or null. */
    private static String geometryName(String resourcePatch) {
        if (resourcePatch == null || resourcePatch.isBlank()) {
            return null;
        }
        try {
            if (BedrockForms.parseJson(resourcePatch) instanceof Map<?, ?> patch
                    && patch.get("geometry") instanceof Map<?, ?> geometry
                    && geometry.get("default") instanceof String name) {
                return name;
            }
        } catch (RuntimeException malformed) {
            return null;
        }
        return null;
    }

    private static double number(Object value, double fallback) {
        return value instanceof Number number ? number.doubleValue() : fallback;
    }
}
