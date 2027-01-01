package org.endstone.endlinkjava.plugin;

import java.util.List;

final class MovementTests {
    private MovementTests() {
    }

    static void feetOnTheFloor() {
        for (int sixteenth = -64 * 16; sixteenth <= 320 * 16; sixteenth++) {
            double floor = sixteenth / 16.0;
            float eyes = (float) floor + (float) BedrockFeet.EYE_HEIGHT;
            check(BedrockFeet.fromEyes(eyes) == floor, "a floor at " + floor + " gave " + BedrockFeet.fromEyes(eyes));
        }
        check(Math.abs(BedrockFeet.fromEyes(71.67) - 70.05) < 1.0E-9, "a player in the air stays where they are");
    }

    private static void check(boolean holds, String what) {
        if (!holds) {
            throw new AssertionError(what);
        }
    }

    static void climbing() {
        check(ladder(BedrockMovementInput.Keys.FORWARD, true) < 0.4, "a backend climbs with the player");
        check(ladder(BedrockMovementInput.Keys.FORWARD | BedrockMovementInput.Keys.JUMP, true) < 0.4,
                "also while they hold jump against the ladder");
        check(ladder(BedrockMovementInput.Keys.JUMP, false) < 0.4, "and while they only hold jump");
        check(ladder(0, false) < 0.5, "and comes down with them");

        LadderPace pace = new LadderPace();
        for (int tick = 0; tick < 20; tick++) {
            check(pace.next(0, tick % 2 == 0 ? 0.42 : 0.1291, 0, false, true, false) == LadderPace.Step.AS_HELD,
                    "swimming up is not climbing");
            check(pace.next(0.2, 0.1176, 0, false, true, false) == LadderPace.Step.AS_HELD,
                    "nor is anything faster than a ladder allows");
        }
        check(vines(0.12, 0) < 0.45, "a backend climbs with a player who also moves along the wall");
        check(vines(0.05, 7) < 0.7, "and with one who lets go now and then");
    }

    private static double vines(double sideways, int letsGoEvery) {
        BedrockMovementInput movement = new BedrockMovementInput();
        double java = 64;
        double javaZ = 0;
        double javaVelocity = 0;
        double bedrock = 64;
        double velocity = 0;
        double worst = 0;
        for (int tick = 0; tick < 400; tick++) {
            boolean climbing = letsGoEvery == 0 || tick % letsGoEvery < letsGoEvery - 3;
            int held = BedrockMovementInput.Keys.LEFT | (climbing ? BedrockMovementInput.Keys.FORWARD : 0);
            BedrockMovementInput.Tick sent = movement.next(0, java, javaZ, -90F, tick == 0, climbing,
                    BedrockMovementInput.Keys.of(held), tick * 50L);
            double wishX = sent.move().getY();
            double wishZ = -sent.move().getX();
            check(Math.abs(wishZ) > 0.5, "the way along the wall stays held");
            bedrock += velocity;
            velocity = wishX > 0.01 ? 0.2 : Math.max(-0.2, (velocity - 0.08) * 0.98);
            if (tick > 10) {
                worst = Math.max(worst, Math.abs(bedrock - java));
            }
            java += javaVelocity;
            javaVelocity = climbing ? 0.1176 : Math.max(-0.15, (javaVelocity - 0.08) * 0.98);
            javaZ -= sideways;
        }
        return worst;
    }

    private static double ladder(int held, boolean wall) {
        BedrockMovementInput movement = new BedrockMovementInput();
        double java = 64;
        double bedrock = 64;
        double velocity = 0;
        double worst = 0;
        for (int tick = 0; tick < 400; tick++) {
            java.util.Set<org.cloudburstmc.protocol.bedrock.data.PlayerAuthInputData> input = movement.next(
                    0, java, 0, 0F, tick == 0, wall, BedrockMovementInput.Keys.of(held), tick * 50L).input();
            boolean jumps = input.contains(org.cloudburstmc.protocol.bedrock.data.PlayerAuthInputData.JUMPING);
            boolean climbs = jumps
                    || input.contains(org.cloudburstmc.protocol.bedrock.data.PlayerAuthInputData.UP);
            if (jumps) {
                velocity = 0.2;
            } else if (input.contains(org.cloudburstmc.protocol.bedrock.data.PlayerAuthInputData.SNEAKING)) {
                velocity = 0;
            }
            bedrock += velocity;
            velocity = climbs && wall ? 0.2 : Math.max(-0.2, (velocity - 0.08) * 0.98);
            if (tick > 10) {
                worst = Math.max(worst, Math.abs(bedrock - java));
            }
            java += held == 0 ? -0.15 : 0.1176;
        }
        return worst;
    }

    static void brokenGround() {
        long ms = 1_000_000L;
        BrokenGround.Spot top = new BrokenGround.Spot(4.5, 65, 4.5);

        BrokenGround silent = new BrokenGround();
        silent.predicted(4, 64, 4, 7, top, ms);
        silent.moved(4.5, 62.1, 4.5);
        check(silent.due(500 * ms) == null, "a slow answer is waited for");
        check(top.equals(silent.due(1100 * ms)), "silence is a refusal");
        check(silent.due(5000 * ms) == null, "and is acted on once");

        BrokenGround refused = new BrokenGround();
        refused.predicted(4, 64, 4, 7, top, ms);
        refused.moved(4.5, 64.2, 4.5);
        check(refused.backendSays(4, 64, 4, 7, 50 * ms) == null && refused.due(200 * ms) == null,
                "a restatement may be older than the break");
        check(top.equals(refused.due(310 * ms)), "a restated block was never broken");

        BrokenGround late = new BrokenGround();
        late.predicted(4, 64, 4, 7, top, ms);
        late.moved(4.5, 63, 4.5);
        late.backendSays(4, 64, 4, 7, 50 * ms);
        late.backendSays(4, 64, 4, 0, 200 * ms);
        check(late.due(2000 * ms) == null, "an honest miner is left alone");
        late.moved(4.5, 64, 4.5);
        check(top.equals(late.backendSays(4, 64, 4, 7, 2100 * ms)), "a block grown back over them lifts them");

        BrokenGround gone = new BrokenGround();
        gone.predicted(4, 64, 4, 7, top, ms);
        gone.backendSays(4, 64, 4, 0, 60 * ms);
        gone.moved(4.5, 60, 4.5);
        check(gone.backendSays(4, 64, 4, 7, 900 * ms) == null, "a block grown back above them does not");

        BrokenGround deeper = new BrokenGround();
        deeper.predicted(4, 64, 4, 7, top, ms);
        deeper.moved(4.5, 64, 4.5);
        deeper.predicted(4, 63, 4, 8, new BrokenGround.Spot(4.5, 64, 4.5), 100 * ms);
        deeper.moved(4.5, 63, 4.5);
        deeper.backendSays(4, 63, 4, 8, 150 * ms);
        check(top.equals(deeper.due(450 * ms)), "digging on goes back to where it began");

        BrokenGround sooner = new BrokenGround();
        sooner.predicted(4, 64, 4, 7, top, ms);
        sooner.backendSays(4, 64, 4, 0, 700 * ms);
        sooner.predicted(4, 64, 4, 0, true, top, 701 * ms);
        sooner.moved(4.5, 64, 4.5);
        sooner.backendSays(4, 64, 4, 0, 715 * ms);
        check(sooner.due(1000 * ms) == null && sooner.due(2500 * ms) == null,
                "a block the backend broke first is not still there");
        sooner.predicted(4, 64, 4, 9, false, top, 2600 * ms);
        sooner.backendSays(4, 64, 4, 9, 2650 * ms);
        check(sooner.due(2950 * ms) == null, "and one that grew back is judged anew");
        sooner.moved(4.5, 64, 4.5);
        check(top.equals(sooner.due(2960 * ms)), "so its refusal still counts");

        BrokenGround beside = new BrokenGround();
        beside.predicted(4, 64, 4, 7, new BrokenGround.Spot(4.5, 65, 6.5), ms);
        beside.moved(4.5, 65, 7.5);
        check(beside.due(4000 * ms) == null, "a hole nobody entered moves nobody");

        BrokenGround chest = new BrokenGround();
        chest.predicted(4, 64, 4, 7, new BrokenGround.Spot(4.5, 65, 6.5), ms);
        chest.moved(4.5, 64.875, 4.8);
        chest.backendSays(4, 64, 4, 7, 50 * ms);
        check(chest.due(2000 * ms) == null, "standing on a low block is not standing in its hole");

        EasedCorrection phase = new EasedCorrection();
        check(phase.agreed(0.4, 0, 10, true).x() == 0.4, "in step the whole difference counts");
        check(phase.agreed(-0.35, 0, 16, false).x() == 0, "out of step a difference that turns round is no difference");
        check(phase.agreed(-0.5, 0, 22, false).x() == -0.35, "and one that stays is made up as far as it stays");
        check(phase.agreed(-0.5, 0, 90, false).x() == 0, "but not from long ago");

        BoatSteering steering = new BoatSteering();
        steering.steer(1, 0, true);
        int used = 0;
        for (int tick = 2; tick < 60; tick++) {
            int side = steering.steer(tick, 60, true);
            check(side >= 0, "it does not steer past where it is going");
            used += side;
        }
        check(used > 8 && Math.abs(steering.yaw() - 60) < 3, "it comes round to the heading: " + steering.yaw());
        steering.corrected(59, 40, 0.0);
        check(Math.abs(steering.yaw() - 40) < 1e-6 && steering.steer(60, 60, true) == 1, "and believes the backend");

        LiquidClick.World pond = (blockX, blockY, blockZ) -> blockY > 63 ? LiquidClick.Cell.EMPTY
                : blockY == 63 ? blockX == 0 ? LiquidClick.Cell.FLOWING : LiquidClick.Cell.SOURCE : LiquidClick.Cell.SOLID;
        org.cloudburstmc.math.vector.Vector3f eyes = org.cloudburstmc.math.vector.Vector3f.from(0.5F, 65.62F, 0.5F);
        LiquidClick.Hit water = LiquidClick.find(eyes, -90, 45, pond, LiquidClick.Kind.SOURCES);
        check(water != null && water.block().getY() == 63 && water.block().getX() == 2,
                "a bucket finds the water it points at: " + water);
        check(LiquidClick.find(eyes, 0, 90, pond, LiquidClick.Kind.SOURCES) == null
                && LiquidClick.find(eyes, 0, 90, pond, LiquidClick.Kind.ANY) != null, "only a boat takes flowing water");
        check(LiquidClick.find(eyes, 0, -30, pond, LiquidClick.Kind.ANY) == null, "and the sky is no water");
        check(LiquidClick.kind("minecraft:oak_chest_boat") == LiquidClick.Kind.ANY
                && LiquidClick.kind("minecraft:water_bucket") == LiquidClick.Kind.NONE, "the items that look for water");

        BedrockMovementInput running = new BedrockMovementInput();
        BedrockMovementInput.Keys sprint = BedrockMovementInput.Keys.of(0x01 | 0x04 | 0x40);
        BedrockMovementInput.Keys walk = BedrockMovementInput.Keys.of(0x01 | 0x04);
        running.next(0, 65, 0, 0, true, false, sprint, 0);
        BedrockMovementInput.Tick stopped = running.next(0, 65, 0.2, 0, true, true, walk, 50);
        check(stopped.input().contains(org.cloudburstmc.protocol.bedrock.data.PlayerAuthInputData.STOP_SPRINTING)
                && !stopped.input().contains(org.cloudburstmc.protocol.bedrock.data.PlayerAuthInputData.UP)
                && !stopped.input().contains(org.cloudburstmc.protocol.bedrock.data.PlayerAuthInputData.UP_LEFT)
                && stopped.move().getY() > 0, "a sprint only ends on a tick without forward: " + stopped);
        check(running.next(0, 65, 0.4, 0, true, true, walk, 100).input()
                .contains(org.cloudburstmc.protocol.bedrock.data.PlayerAuthInputData.UP), "and forward is back on the next");
    }

    static void easing() {
        EasedCorrection easing = new EasedCorrection();
        check(!easing.active() && easing.next() == null, "nothing to ease at first");
        check(EasedCorrection.bearable(0.4, -1.9, -1.9, 2), "a jump out of step is not a wrong place");
        check(!EasedCorrection.bearable(2.1, 0, 0, 2) && !EasedCorrection.bearable(0, 2.6, 0, 2),
                "but too far either way is");
        check(!easing.begin(0.05, 0, 0.05) && !easing.active(), "a hair is left alone");
        check(easing.begin(0.6, -0.3, 0.9), "half a block is not");
        double moved = 0;
        double sunk = 0;
        for (int id = 5; easing.next() != null; id++) {
            easing.sent(id, id == 6 ? easing.next().level() : easing.next());
        }
        check(easing.active(), "it is not over before the client has answered");
        check(easing.confirmed(4) == null, "an older teleport is not a step");
        for (int id = 5; id < 5 + EasedCorrection.STEPS; id++) {
            EasedCorrection.Step landed = easing.confirmed(id);
            moved += landed.z();
            sunk += landed.y();
        }
        check(Math.abs(moved - 0.9) < 1e-9, "the steps add up to the whole way");
        check(Math.abs(sunk + 0.2) < 1e-9, "but not through a floor");
        check(!easing.active() && easing.confirmed(5) == null, "and then it is over");
        EasedCorrection.Push lost = EasedCorrection.lostInTheAir(0, 0.2353, 0, 0.16, 1);
        check(lost.x() == 0 && Math.abs(lost.z() - (0.2353 - 0.16 * 0.91) * 0.91) < 1e-9, "speed lost at a corner comes back");
        check(EasedCorrection.lostInTheAir(0, 0.15, 0, 0.16, 0) == EasedCorrection.Push.NONE, "rounding is not lost speed");
        check(EasedCorrection.lostInTheAir(0, 0.9, 0, 0.1, 0) == EasedCorrection.Push.NONE, "and a launch is not either");
        check(EasedCorrection.lostInTheAir(0, 0.17, -0.33, 0.31, 1) == EasedCorrection.Push.NONE,
                "a player who climbs a block is not pushed off it");
        check(EasedCorrection.stopped(-1.88, 0, 1.17) && EasedCorrection.stopped(4.38, -0.1, -2.36),
                "a throw that ended at a wall on the backend");
        check(!EasedCorrection.stopped(-1.84, 0.68, 0.93) && !EasedCorrection.stopped(1.88, 0, 1.17)
                && !EasedCorrection.stopped(-0.6, 0, 1.17) && !EasedCorrection.stopped(-1.88, 0, 0.28),
                "but not one that flies on, is ahead, is close or is a walk");
        easing.begin(1, 0, 0);
        easing.pushing(lost);
        EasedCorrection glide = new EasedCorrection();
        check(!glide.glide(0.05, 0.05) && glide.glide(0.5, 0), "a hair is no push");
        EasedCorrection.Push slid = glide.takePush(true, false);
        check(glide.next().x() == 0 && Math.abs(slid.x() - 0.227) < 1e-9, "a push moves nobody by itself");
        glide.sent(9, glide.next());
        check(glide.active() && glide.confirmed(9, 100) != null && !glide.active(), "one answer ends it");
        check(glide.resting(103) && !glide.resting(104), "and it is given time to work");
        double way = 0;
        for (double speed = slid.x(); speed > 1e-6; speed *= 0.546) {
            way += speed;
        }
        check(Math.abs(way - 0.5) < 0.01, "on the ground it covers the whole way: " + way);
        glide.glide(2, 0);
        check(Math.abs(glide.takePush(true, false).x() - 0.3) < 1e-9, "a long way is not a launch");
        check(!glide.levelAgain(0.5, 200) && glide.levelAgain(0.5, 206) && !glide.levelAgain(0.5, 300),
                "a step up is waited for once");
        EasedCorrection deep = new EasedCorrection();
        check(deep.agreedDepth(-1.4, 300) == 0 && deep.agreedDepth(-1.2, 306) == -1.2
                && deep.agreedDepth(0.9, 312) == 0 && deep.agreedDepth(0.2, 318) == 0,
                "a height in water counts once two corrections agree, and bobbing does not");
        check(deep.glide(0, -1.2, 0), "a swimmer is pushed down as well");
        check(Math.abs(deep.takeSwimmingPush().y() + 0.24) < 1e-9, "by what the water leaves of it");
        for (int delay : new int[] {1, 3, 6}) {
            LaunchMatch match = new LaunchMatch();
            match.thrown(0, 0.85, -2.7, 9, 100);
            check(match.backendSays(0, 0.755, -1.474, 100) == EasedCorrection.Push.NONE, "the client has not answered yet");
            EasedCorrection.Push slowed = match.confirmed(9, false, 100 + delay);
            double speed = -2.7;
            double client = 0;
            for (int tick = 0; tick < 22; tick++) {
                if (tick == delay) {
                    speed += slowed.z();
                }
                client += speed;
                speed *= 0.91;
            }
            double backend = -2.7;
            speed = -1.474;
            for (int tick = 1; tick < 22; tick++) {
                backend += speed;
                speed *= 0.91;
            }
            check(Math.abs(client - backend) < 0.5, "both land in one place after " + delay + " ticks: " + client + " " + backend);
        }
        LaunchMatch both = new LaunchMatch();
        both.thrown(0, 0.85, -2.7, 9, 100);
        both.backendSays(0, 0.755, -1.474, 100);
        check(both.confirmed(9, true, 104) == EasedCorrection.Push.NONE, "thrown from the ground on both sides");
        both.thrown(0, 0.85, -2.7, 9, 100);
        both.backendSays(0, 0.755, -2.457, 100);
        check(both.confirmed(9, false, 104) == EasedCorrection.Push.NONE, "thrown out of the air on both sides");
        check(!EasedCorrection.launches(0.51, 0.4, -0.22) && EasedCorrection.launches(0, 0.85, -2.7)
                && EasedCorrection.launches(0, 0.9, 0), "a hit is not a launch plate");
        check(easing.takePush() == lost && easing.takePush() == EasedCorrection.Push.NONE, "it is given once");
    }

    static void enchantedGear() {
        check(GearAttributes.of(null, null, null, null).equals(GearAttributes.NONE), "bare hands change nothing");
        GearAttributes worn = GearAttributes.of(enchanted(8, 1), enchanted(37, 2), enchanted(7, 3), enchanted(15, 5));
        check(worn.equals(new GearAttributes(3, 2, 1, 5)), "each enchantment is read off its own piece: " + worn);
        check(GearAttributes.of(enchanted(7, 3), enchanted(7, 3), enchanted(15, 5), enchanted(7, 3))
                .equals(GearAttributes.NONE), "and counts nowhere else");
        double[] expected = {1, 0.6, 1, 26};
        for (int index = 0; index < expected.length; index++) {
            check(Math.abs(worn.values().get(index).base() - expected[index]) < 1e-9, "value " + index);
        }
        double[] plain = {0, 0.3, 0.2, 0};
        for (int index = 0; index < plain.length; index++) {
            check(Math.abs(GearAttributes.NONE.values().get(index).base() - plain[index]) < 1e-9, "plain " + index);
        }
    }

    private static org.cloudburstmc.protocol.bedrock.data.inventory.ItemData enchanted(int id, int level) {
        org.cloudburstmc.nbt.NbtMap entry = org.cloudburstmc.nbt.NbtMap.builder()
                .putShort("id", (short) id).putShort("lvl", (short) level).build();
        return org.cloudburstmc.protocol.bedrock.data.inventory.ItemData.builder()
                .definition(new org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition(
                        "minecraft:test", 1, false))
                .count(1)
                .tag(org.cloudburstmc.nbt.NbtMap.builder()
                        .putList("ench", org.cloudburstmc.nbt.NbtType.COMPOUND, List.of(entry)).build())
                .build();
    }

    static void beds() {
        org.cloudburstmc.protocol.bedrock.data.entity.EntityDataType<Byte> flags =
                org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes.PLAYER_FLAGS;
        org.cloudburstmc.math.vector.Vector3i place = org.cloudburstmc.math.vector.Vector3i.from(673, 110, 1874);
        org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap data =
                new org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap();
        BedState bed = new BedState();
        check(bed.read(null) == BedState.Change.NONE && bed.read(data) == BedState.Change.NONE, "nothing said, nobody lies down");
        data.put(org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes.BED_POSITION, place);
        check(bed.read(data) == BedState.Change.NONE && bed.lyingIn() == null, "a bed alone is not sleep");
        data = new org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap();
        data.put(flags, (byte) 2);
        check(bed.read(data) == BedState.Change.LAY_DOWN && place.equals(bed.lyingIn()), "the flag lays them in it");
        check(bed.read(data) == BedState.Change.NONE, "once");
        data.put(flags, (byte) 4);
        check(bed.read(data) == BedState.Change.GOT_UP && bed.lyingIn() == null, "and clearing it gets them up");
    }

    static void crouching() {
        org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap data =
                new org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap();
        check(!BedrockEntityAppearance.read(data).mentionsPose(), "nothing said is no pose");
        data.setFlag(org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag.SNEAKING, true);
        check(BedrockEntityAppearance.read(data).javaPose() == 5, "sneaking crouches");
        data.setFlag(org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag.SNEAKING, false);
        BedrockEntityAppearance up = BedrockEntityAppearance.read(data);
        check(up.mentionsPose() && up.javaPose() == 0, "and letting go stands up again");
        gliding();
    }

    private static void gliding() {
        org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap data =
                new org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap();
        data.setFlag(org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag.GLIDING, true);
        BedrockEntityAppearance wings = BedrockEntityAppearance.read(data);
        check(wings.mentionsSharedFlags() && wings.javaSharedFlags() == 0x80 && wings.javaPose() == 1,
                "another player's glide is drawn");
        data.setFlag(org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag.GLIDING, false);
        BedrockEntityAppearance landed = wings.merge(BedrockEntityAppearance.read(data));
        check(landed.javaSharedFlags() == 0 && landed.javaPose() == 0, "and so is its end");

        long settled = 2 * JavaGlide.SETTLE_NANOS;
        JavaGlide glide = new JavaGlide();
        check(!glide.start(false, 0) && !glide.active(), "nobody glides without wings");
        check(glide.start(true, 0) && glide.active(), "a launch is a glide");
        check(!glide.tick(true), "which goes on in the air");
        check(!glide.backendSays(false, 1), "an answer from before the launch does not end it");
        check(glide.tick(false) && !glide.active(), "landing or taking the wings off does");
        check(!glide.tick(false), "once");
        glide.start(true, 0);
        check(!glide.backendSays(true, 1) && glide.backendSays(false, 2), "a backend can end a glide it saw");
        glide.start(true, 0);
        check(glide.backendSays(false, settled) && !glide.active(), "or one it never accepted");
        check(!glide.backendSays(false, settled), "and says so once");
    }
}
