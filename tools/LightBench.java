import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Column;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Dense;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Section;
import org.endstone.endlinkjava.protocol.latest.Java776Chunk.Uniform;
import org.endstone.endlinkjava.protocol.latest.Java776ChunkEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776Light;
import org.endstone.endlinkjava.protocol.latest.Java776Neighbourhood;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;

public final class LightBench {
    private static final int SECTIONS = 24;

    private static int[][] column(long seed, int kind, int states, int[] emitters) {
        Random random = new Random(seed);
        int[][] sections = new int[SECTIONS][];
        int filled = kind == 2 ? 16 : 9;
        for (int s = 0; s < filled; s++) {
            int[] blocks = new int[4096];
            for (int at = 0; at < 4096; at++) {
                int y = s * 16 + (at >> 8);
                int roll = random.nextInt(1000);
                blocks[at] = switch (kind) {
                    case 0 -> y < 100 ? 1 : 0;
                    case 1 -> y < 60 && roll < 700 ? 1 : roll < 40 ? emitters[random.nextInt(emitters.length)]
                            : roll < 80 ? random.nextInt(states) : 0;
                    default -> roll < 250 ? emitters[random.nextInt(emitters.length)]
                            : roll < 400 ? random.nextInt(states) : roll < 500 ? 1 : 0;
                };
            }
            sections[s] = blocks;
        }
        return sections;
    }

    public static void main(String[] args) throws Exception {
        Java776Light light = Java776Light.load();
        List<Integer> lit = new ArrayList<>();
        for (int state = 0; state < light.size(); state++) {
            if (light.emission(state) > 0) {
                lit.add(state);
            }
        }
        int[] emitters = lit.stream().mapToInt(Integer::intValue).toArray();
        Java776ChunkEncoder encoder = new Java776ChunkEncoder(8 << 20, 0, 65, light);
        for (int kind = 0; kind < 3; kind++) {
            int[][][] columns = new int[9][][];
            for (int slot = 0; slot < 9; slot++) {
                columns[slot] = slot == 7 ? null : column(kind * 100L + slot, kind, light.size(), emitters);
            }
            Java776Neighbourhood around = neighbourhood(columns);
            List<Section> sections = new ArrayList<>();
            for (int[] blocks : columns[4]) {
                sections.add(blocks == null ? new Uniform(0, 0) : new Dense(blocks, 0));
            }
            Column column = new Column(0, 0, -64, sections, List.of());
            byte[] packet = null;
            long best = Long.MAX_VALUE;
            for (int run = 0; run < 60; run++) {
                long start = System.nanoTime();
                packet = encoder.lightUpdate(column, around);
                best = Math.min(best, System.nanoTime() - start);
            }
            System.out.printf("world %d: %.2f ms, %s%n", kind, best / 1e6, HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(packet)).substring(0, 16));
        }
    }

    private static Java776Neighbourhood neighbourhood(int[][][] columns) throws Exception {
        var constructor = Class.forName("org.endstone.endlinkjava.plugin.LightNeighbourhood")
                .getDeclaredConstructor(int[][][].class);
        constructor.setAccessible(true);
        return (Java776Neighbourhood) constructor.newInstance((Object) columns);
    }
}
