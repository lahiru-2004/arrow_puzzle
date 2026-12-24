package com.nebula.arrowsurge;

import java.util.Random;

/**
 * Arrow Surge level engine.
 * A cell contains an arrow: direction (UP/RIGHT/DOWN/LEFT) + jump length.
 * Tapping a cell increments its direction (length stays fixed).
 * A cell is FREE when following its arrow leaves the board without crossing
 * another occupied cell. Clear every cell to win the level.
 *
 * Levels are generated from a seed and validated with a greedy solver, so
 * every one of the 100 levels is guaranteed solvable and deterministic.
 */
public final class GameEngine {

    public static final int[][] DIRS = {{-1,0},{0,1},{1,0},{0,-1}}; // U R D L

    private GameEngine() {}

    /** board[r][c] = dir*4 + (len-1), or -1 for empty. */
    public static int[] generate(int level, Random rng) {
        int size = sizeForLevel(level);
        int target = targetCells(level, size);
        int maxTries = 500;
        for (int attempt = 0; attempt < maxTries; attempt++) {
            int[] cells = tryGenerate(size, target, rng);
            if (cells != null) return encode(cells, size);
        }
        // Fallback: small easy board (never expected to hit)
        return encode(tryGenerate(Math.max(3,size-2), 6, new Random(level * 7919L)), Math.max(3,size-2));
    }

    private static int sizeForLevel(int level) {
        if (level <= 10)  return 4;
        if (level <= 25)  return 5;
        if (level <= 45)  return 6;
        if (level <= 70)  return 7;
        if (level <= 88)  return 8;
        return 9;
    }

    private static int targetCells(int level, int size) {
        double density = 0.18 + 0.44 * (level / 100.0);
        int t = (int) Math.round(size * size * density);
        int cap = (size * size) / 2;              // never overcrowded
        return Math.max(4, Math.min(t, cap));
    }

    /** Returns list of packed cells (r,c,dir,len) as int r<<12|c<<8|dir<<4|(len-1), or null on failure. */
    private static int[] tryGenerate(int size, int target, Random rng) {
        boolean[][] occ = new boolean[size][size];
        java.util.ArrayList<int[]> placed = new java.util.ArrayList<>();
        int failBudget = 25;
        while (placed.size() < target && failBudget > 0) {
            int r = rng.nextInt(size), c = rng.nextInt(size);
            if (occ[r][c]) { failBudget--; continue; }
            int dir = rng.nextInt(4);
            int len = pickLength(r, c, dir, size, occ, rng);
            if (len == 0) { failBudget--; continue; }
            occ[r][c] = true;
            placed.add(new int[]{r, c, dir, len});
        }
        if (placed.size() < Math.max(4, target - 2)) return null;
        // Validate: greedy solver must clear the whole board.
        if (!solvable(placed, size)) return null;
        int[] out = new int[placed.size()];
        for (int i = 0; i < placed.size(); i++) {
            int[] p = placed.get(i);
            out[i] = (p[0] << 12) | (p[1] << 8) | (p[2] << 4) | (p[3] - 1);
        }
        return out;
    }

    private static int pickLength(int r, int c, int dir, int size, boolean[][] occ, Random rng) {
        int dr = DIRS[dir][0], dc = DIRS[dir][1];
        int maxReach = 0;
        for (int k = 1; ; k++) {
            int nr = r + dr * k, nc = c + dc * k;
            if (nr < 0 || nr >= size || nc < 0 || nc >= size) break;   // exits at k
            if (occ[nr][nc]) break;                                     // blocked by neighbor
            maxReach = k;                                               // can fly over empties up to exit
        }
        // exit distance = number of steps until leaving board
        int exitDist = exitDistance(r, c, dir, size);
        if (exitDist <= 1) return 0;                                    // would always be free: boring
        // choose a length that currently points at a blocker (needs rotation) or reaches exit
        java.util.ArrayList<Integer> lens = new java.util.ArrayList<>();
        for (int len = 1; len < exitDist; len++) {
            int br = r + dr * len, bc = c + dc * len;
            if (br >= 0 && br < size && bc >= 0 && bc < size && occ[br][bc]) lens.add(len);
        }
        if (!lens.isEmpty() && rng.nextFloat() < 0.75f) {
            return lens.get(rng.nextInt(lens.size()));
        }
        return 1 + rng.nextInt(exitDist - 1);
    }

    public static int exitDistance(int r, int c, int dir, int size) {
        int dr = DIRS[dir][0], dc = DIRS[dir][1];
        int d = 0;
        int rr = r, cc = c;
        while (true) {
            rr += dr; cc += dc; d++;
            if (rr < 0 || rr >= size || cc < 0 || cc >= size) return d;
        }
    }

    /** Is the cell currently free to fly off? */
    public static boolean isFree(int r, int c, int dir, int len, int size, boolean[][] occ) {
        int dr = DIRS[dir][0], dc = DIRS[dir][1];
        int rr = r, cc = c;
        for (int k = 1; k <= len; k++) {
            rr += dr; cc += dc;
            if (rr < 0 || rr >= size || cc < 0 || cc >= size) return true;
            if (occ[rr][cc] && !(rr == r && cc == c)) return false;
        }
        return occ[rr][cc] == false || (rr == r && cc == c);
    }

    /** Greedy solver: repeatedly launch any free cell; success if all cleared. */
    private static boolean solvable(java.util.ArrayList<int[]> cells, int size) {
        boolean[][] occ = new boolean[size][size];
        for (int[] p : cells) occ[p[0]][p[1]] = true;
        int remaining = cells.size();
        boolean progress = true;
        while (remaining > 0 && progress) {
            progress = false;
            for (int[] p : cells) {
                int r = p[0], c = p[1], dir = p[2], len = p[3];
                if (!occ[r][c]) continue;
                for (int turn = 0; turn < 4; turn++) {
                    int d = (dir + turn) & 3;
                    if (isFree(r, c, d, len, size, occ)) {
                        occ[r][c] = false;
                        remaining--;
                        progress = true;
                        break;
                    }
                }
            }
        }
        return remaining == 0;
    }

    private static int[] encode(int[] packedCells, int size) {
        int[] out = new int[packedCells.length + 1];
        out[0] = size;
        System.arraycopy(packedCells, 0, out, 1, packedCells.length);
        return out;
    }

    public static int sizeOf(int[] encoded) { return encoded[0]; }
    public static int cellCount(int[] encoded) { return encoded.length - 1; }
    public static int rowOf(int cell) { return (cell >> 12) & 0xF; }
    public static int colOf(int cell) { return (cell >> 8) & 0xF; }
    public static int dirOf(int cell) { return (cell >> 4) & 0x3; }
    public static int lenOf(int cell) { return (cell & 0x3) + 1; }
}
