/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.entity.EntityLinkData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class BedrockEntityLinks {
    static final long NO_ENTITY = -1L;
    private static final int MAX_LINKS = 1024;

    private final Map<Long, List<Long>> passengers = new HashMap<>();
    private final Map<Long, Long> vehicles = new HashMap<>();
    private final Map<Long, Long> leashes = new HashMap<>();

    List<Long> apply(EntityLinkData link) {
        List<Long> changed = new ArrayList<>(2);
        long vehicle = link.getFrom();
        long rider = link.getTo();
        if (link.getType() == EntityLinkData.Type.REMOVE) {
            Long current = vehicles.get(rider);
            if (current != null && current == vehicle) {
                dismount(rider, changed);
            }
            return changed;
        }
        if (vehicle == rider || vehicles.size() >= MAX_LINKS && !vehicles.containsKey(rider)) {
            return changed;
        }
        Long current = vehicles.get(rider);
        if (current != null && current != vehicle) {
            dismount(rider, changed);
        }
        List<Long> riders = passengers.computeIfAbsent(vehicle, ignored -> new ArrayList<>());
        List<Long> before = List.copyOf(riders);
        if (link.getType() == EntityLinkData.Type.RIDER) {
            riders.remove(Long.valueOf(rider));
            riders.add(0, rider);
        } else if (!riders.contains(rider)) {
            riders.add(rider);
        }
        vehicles.put(rider, vehicle);
        if (!before.equals(riders)) {
            changed.add(vehicle);
        }
        return changed;
    }

    private void dismount(long rider, List<Long> changed) {
        Long vehicle = vehicles.remove(rider);
        if (vehicle == null) {
            return;
        }
        List<Long> riders = passengers.get(vehicle);
        if (riders != null && riders.remove(Long.valueOf(rider))) {
            changed.add(vehicle);
            if (riders.isEmpty()) {
                passengers.remove(vehicle);
            }
        }
    }

    List<Long> passengers(long vehicle) {
        return List.copyOf(passengers.getOrDefault(vehicle, List.of()));
    }

    long vehicleOf(long rider) {
        return vehicles.getOrDefault(rider, NO_ENTITY);
    }

    boolean leash(long leashed, long holder) {
        if (holder == NO_ENTITY) {
            return leashes.remove(leashed) != null;
        }
        if (leashes.size() >= MAX_LINKS && !leashes.containsKey(leashed)) {
            return false;
        }
        Long before = leashes.put(leashed, holder);
        return before == null || before != holder;
    }

    long holderOf(long leashed) {
        return leashes.getOrDefault(leashed, NO_ENTITY);
    }

    List<Long> leashedTo(long holder) {
        List<Long> leashed = new ArrayList<>();
        leashes.forEach((from, to) -> {
            if (to == holder) {
                leashed.add(from);
            }
        });
        return leashed;
    }

    List<Long> remove(long entity) {
        List<Long> changed = new ArrayList<>(2);
        dismount(entity, changed);
        List<Long> riders = passengers.remove(entity);
        if (riders != null) {
            riders.forEach(vehicles::remove);
        }
        leashes.remove(entity);
        leashes.values().removeIf(holder -> holder == entity);
        return changed;
    }

    void clear() {
        passengers.clear();
        vehicles.clear();
        leashes.clear();
    }
}
