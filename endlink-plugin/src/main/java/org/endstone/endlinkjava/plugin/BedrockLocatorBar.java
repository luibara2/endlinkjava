/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.LocatorBarWaypoint;
import org.cloudburstmc.protocol.bedrock.packet.LocatorBarPacket;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongFunction;

final class BedrockLocatorBar {
    static final int TRACK = 0;
    static final int UNTRACK = 1;
    static final int UPDATE = 2;
    private static final int MOST = 1_024;

    record Change(int operation, UUID id, int color, int x, int y, int z) {
    }

    private static final class Point {
        private boolean visible = true;
        private LocatorBarWaypoint.WorldPosition position;
        private int color = -1;
        private Long entity;
        private UUID shown;
    }

    private final Map<UUID, Point> points = new HashMap<>();

    List<Change> apply(LocatorBarPacket packet, long self, int dimension, LongFunction<UUID> entities) {
        List<Change> changes = new ArrayList<>();
        for (LocatorBarPacket.Payload payload : packet.getWaypoints()) {
            UUID handle = payload.getGroupHandle();
            LocatorBarWaypoint said = payload.getWaypoint();
            if (handle == null || said == null) {
                continue;
            }
            if (payload.getActionFlag() == LocatorBarPacket.Action.REMOVE) {
                Point gone = points.remove(handle);
                if (gone != null && gone.shown != null) {
                    changes.add(new Change(UNTRACK, gone.shown, 0, 0, 0, 0));
                }
                continue;
            }
            Point point = points.get(handle);
            if (point == null) {
                if (points.size() >= MOST) {
                    continue;
                }
                point = new Point();
                points.put(handle, point);
            }
            if (said.getVisible() != null) {
                point.visible = said.getVisible();
            }
            if (said.getWorldPosition() != null) {
                point.position = said.getWorldPosition();
            }
            if (said.getColor() != null) {
                point.color = said.getColor().getRGB() & 0xffffff;
            }
            if (said.getEntityUniqueId() != null) {
                point.entity = said.getEntityUniqueId();
            }
            show(handle, point, self, dimension, entities, changes);
        }
        return changes;
    }

    record Body(UUID id, double x, double y, double z) {
    }

    List<Change> follow(long self, int dimension, LongFunction<Body> bodies) {
        List<Change> changes = new ArrayList<>();
        for (Map.Entry<UUID, Point> entry : points.entrySet()) {
            Point point = entry.getValue();
            Body body = point.entity == null || point.entity == self || !point.visible
                    ? null : bodies.apply(point.entity);
            if (body == null) {
                continue;
            }
            Vector3f at = Vector3f.from(Math.floor(body.x()), Math.floor(body.y()), Math.floor(body.z()));
            if (body.id().equals(point.shown) && point.position.getDimension() == dimension
                    && at.equals(point.position.getPosition().floor().toFloat())) {
                continue;
            }
            point.position = new LocatorBarWaypoint.WorldPosition(at, dimension);
            show(entry.getKey(), point, self, dimension, unique -> body.id(), changes);
        }
        return changes;
    }

    List<Change> snapshot() {
        List<Change> changes = new ArrayList<>();
        for (Point point : points.values()) {
            if (point.shown != null) {
                changes.add(change(TRACK, point));
            }
        }
        return changes;
    }

    private static Change change(int operation, Point point) {
        return new Change(operation, point.shown, point.color, point.position.getPosition().getFloorX(),
                point.position.getPosition().getFloorY(), point.position.getPosition().getFloorZ());
    }

    List<Change> clear() {
        List<Change> changes = new ArrayList<>();
        for (Point point : points.values()) {
            if (point.shown != null) {
                changes.add(new Change(UNTRACK, point.shown, 0, 0, 0, 0));
            }
        }
        points.clear();
        return changes;
    }

    private static void show(UUID handle, Point point, long self, int dimension, LongFunction<UUID> entities,
            List<Change> changes) {
        boolean wanted = point.visible && point.position != null && point.position.getPosition() != null
                && point.position.getDimension() == dimension
                && (point.entity == null || point.entity != self);
        UUID entity = point.entity == null ? null : entities.apply(point.entity);
        UUID id = !wanted ? null : entity == null ? handle : entity;
        if (point.shown != null && !point.shown.equals(id)) {
            changes.add(new Change(UNTRACK, point.shown, 0, 0, 0, 0));
            point.shown = null;
        }
        if (id == null) {
            return;
        }
        int operation = point.shown == null ? TRACK : UPDATE;
        point.shown = id;
        changes.add(change(operation, point));
    }
}
