package dev.nordfjell.regen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

record CleanupArea(int x, int z) {
    static List<CleanupArea> circle(int centerX, int centerZ, int radius) {
        List<CleanupArea> result = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz <= radius * radius) {
                    result.add(new CleanupArea(centerX + dx, centerZ + dz));
                }
            }
        }
        result.sort(Comparator.comparingInt(point -> point.distanceSquared(centerX, centerZ)));
        return List.copyOf(result);
    }

    private int distanceSquared(int centerX, int centerZ) {
        int dx = x - centerX;
        int dz = z - centerZ;
        return dx * dx + dz * dz;
    }
}
