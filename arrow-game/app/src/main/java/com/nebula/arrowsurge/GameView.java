package com.nebula.arrowsurge;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Touch-driven arrow board. Tap a tile to rotate its arrow 90 degrees
 * clockwise. Arrows that have a clear flight path automatically launch
 * off the board in cascading waves. Clear all arrows to win.
 */
public class GameView extends View {

    public interface GameListener {
        void onLevelComplete(int level, int taps, int stars);
        void onRemainingChanged(int remaining);
    }

    // Theme palettes per zone: levels 1-20, 21-40, 41-60, 61-80, 81-100
    private static final int[][] PALETTES = {
        {0xFF7C4DFF, 0xFF536DFE}, {0xFF00BFA5, 0xFF1DE9B6},
        {0xFFFF6D00, 0xFFFFC400}, {0xFFEC407A, 0xFF7C4DFF},
        {0xFF00E5FF, 0xFF651FFF},
    };

    private int level;
    private int size;
    private int[] row, col, dirs, lens;
    private boolean[] alive;
    private int cellsLeft;
    private int taps;
    private boolean won;

    private GameListener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final List<FlyAnim> flyAnims = new ArrayList<>();
    private boolean animLoopActive = false;
    private long lastFrameNanos;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrowPath = new Path();
    private final RectF rect = new RectF();

    private float boardLeft, boardTop, cellSize, gap;
    private int accentA, accentB;

    private static class FlyAnim {
        int len, dir;
        float progress;
        float fromX, fromY, toX, toY;
    }

    public GameView(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    public void setListener(GameListener l) { listener = l; }

    public void loadLevel(int lvl) {
        handler.removeCallbacksAndMessages(null);
        level = lvl;
        int[] enc = GameEngine.generate(lvl, new Random(0xA000L + (long) lvl * 1315423911L));
        size = GameEngine.sizeOf(enc);
        int n = GameEngine.cellCount(enc);
        row = new int[n]; col = new int[n]; dirs = new int[n]; lens = new int[n];
        alive = new boolean[n];
        for (int i = 0; i < n; i++) {
            int p = enc[i + 1];
            row[i] = GameEngine.rowOf(p);
            col[i] = GameEngine.colOf(p);
            dirs[i] = GameEngine.dirOf(p);
            lens[i] = GameEngine.lenOf(p);
            alive[i] = true;
        }
        cellsLeft = n;
        taps = 0;
        won = false;
        flyAnims.clear();
        animLoopActive = false;
        int pal = Math.min(4, (lvl - 1) / 20);
        accentA = PALETTES[pal][0];
        accentB = PALETTES[pal][1];
        if (listener != null) listener.onRemainingChanged(cellsLeft);
        handler.postDelayed(launchTick, 350);
        invalidate();
    }

    public int getLevel() { return level; }
    public int getTaps() { return taps; }

    // ---------- geometry ----------
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (size == 0) return;
        float side = Math.min(w, h) * 0.92f;
        cellSize = side / size;
        boardLeft = (w - side) / 2f;
        boardTop = (h - side) / 2f;
        gap = cellSize * 0.08f;
    }

    private float cx(int c) { return boardLeft + (c + 0.5f) * cellSize; }
    private float cy(int r) { return boardTop + (r + 0.5f) * cellSize; }

    // ---------- touch ----------
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() != MotionEvent.ACTION_DOWN || won || size == 0)
            return super.onTouchEvent(e);
        int idx = idxAt(e.getX(), e.getY());
        if (idx >= 0 && alive[idx]) {
            performClick();
            taps++;
            dirs[idx] = (dirs[idx] + 1) & 3;   // rotate clockwise
            invalidate();
            handler.removeCallbacks(launchTick);
            handler.postDelayed(launchTick, 110);
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override public boolean performClick() {
        return super.performClick();
    }

    private int idxAt(float x, float y) {
        int c = (int) ((x - boardLeft) / cellSize);
        int r = (int) ((y - boardTop) / cellSize);
        if (r < 0 || r >= size || c < 0 || c >= size) return -1;
        for (int i = 0; i < row.length; i++)
            if (alive[i] && row[i] == r && col[i] == c) return i;
        return -1;
    }

    // ---------- launching ----------
    private final Runnable launchTick = new Runnable() {
        @Override public void run() {
            boolean launched = launchFreeCells();
            if (!launched && flyAnims.isEmpty()) {
                if (cellsLeft == 0 && !won) win();
                else if (listener != null) listener.onRemainingChanged(cellsLeft);
                return;
            }
            handler.postDelayed(this, launched ? 260 : 90);
        }
    };

    private boolean[][] occupancy() {
        boolean[][] occ = new boolean[size][size];
        for (int i = 0; i < row.length; i++)
            if (alive[i]) occ[row[i]][col[i]] = true;
        return occ;
    }

    private boolean launchFreeCells() {
        boolean[][] occ = occupancy();
        boolean any = false;
        for (int i = 0; i < row.length; i++) {
            if (!alive[i]) continue;
            if (GameEngine.isFree(row[i], col[i], dirs[i], lens[i], size, occ)) {
                alive[i] = false;
                cellsLeft--;
                any = true;
                FlyAnim a = new FlyAnim();
                a.len = lens[i];
                a.dir = dirs[i];
                a.fromX = cx(col[i]);
                a.fromY = cy(row[i]);
                float dist = Math.max(getWidth(), getHeight()) * 1.1f;
                a.toX = a.fromX + GameEngine.DIRS[dirs[i]][1] * dist;
                a.toY = a.fromY + GameEngine.DIRS[dirs[i]][0] * dist;
                flyAnims.add(a);
                occ[row[i]][col[i]] = false;
            }
        }
        if (any) {
            startAnimLoop();
            if (listener != null) listener.onRemainingChanged(cellsLeft);
        }
        return any;
    }

    private void startAnimLoop() {
        if (!animLoopActive) {
            animLoopActive = true;
            lastFrameNanos = System.nanoTime();
            postOnAnimation(animator);
        }
    }

    private final Runnable animator = new Runnable() {
        @Override public void run() {
            long now = System.nanoTime();
            float dt = (now - lastFrameNanos) / 1_000_000_000f;
            lastFrameNanos = now;
            boolean stillFlying = false;
            List<FlyAnim> done = new ArrayList<>();
            for (FlyAnim a : flyAnims) {
                a.progress += dt * 2.6f;
                if (a.progress < 1f) stillFlying = true; else done.add(a);
            }
            flyAnims.removeAll(done);
            invalidate();
            if (stillFlying) postOnAnimation(this);
            else animLoopActive = false;
        }
    };

    private void win() {
        won = true;
        int stars = 3;
        int par = row.length * 2;
        if (taps > par) stars = 2;
        if (taps > par * 2) stars = 1;
        if (listener != null) listener.onLevelComplete(level, taps, stars);
    }

    // ---------- drawing ----------
    @Override protected void onDraw(Canvas canvas) {
        if (size == 0 || getWidth() == 0 || row == null) return;
        canvas.drawColor(0xFF0D1024);

        float side = cellSize * size;
        rect.set(boardLeft - gap * 2, boardTop - gap * 2,
                 boardLeft + side + gap * 2, boardTop + side + gap * 2);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setShader(new RadialGradient(rect.centerX(), rect.centerY(), side * 0.85f,
                0xFF1C2350, 0xFF121631, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, cellSize * 0.3f, cellSize * 0.3f, fillPaint);
        fillPaint.setShader(null);

        boolean[][] occ = occupancy();
        long t = System.currentTimeMillis();

        for (int i = 0; i < row.length; i++) {
            if (!alive[i]) continue;
            boolean free = GameEngine.isFree(row[i], col[i], dirs[i], lens[i], size, occ);
            float x = cx(col[i]), y = cy(row[i]);
            float s = (cellSize - gap * 2)
                    * (free ? 1f + 0.03f * (float) Math.sin(t / 220.0 + i) : 1f);
            rect.set(x - s / 2, y - s / 2, x + s / 2, y + s / 2);
            fillPaint.setColor(free ? blend(accentA, Color.WHITE, 0.18f) : 0xFF2A3160);
            canvas.drawRoundRect(rect, s * 0.28f, s * 0.28f, fillPaint);
            if (free) {
                glowPaint.setStyle(Paint.Style.STROKE);
                glowPaint.setStrokeWidth(cellSize * 0.05f);
                glowPaint.setColor(blend(accentB, Color.TRANSPARENT, 0.55f));
                canvas.drawRoundRect(rect, s * 0.28f, s * 0.28f, glowPaint);
            }
            drawArrow(canvas, x, y, dirs[i], lens[i], free ? Color.WHITE : 0xFFB9C2FF);
        }

        for (FlyAnim a : flyAnims) {
            float p = Math.min(1f, a.progress);
            float ease = p * p;
            float x = a.fromX + (a.toX - a.fromX) * ease;
            float y = a.fromY + (a.toY - a.fromY) * ease;
            drawArrow(canvas, x, y, a.dir, a.len, blend(accentB, Color.WHITE, 0.25f));
        }
    }

    /** Draws an arrow glyph centered at (x,y) pointing in direction dir. */
    private void drawArrow(Canvas c, float x, float y, int dir, int len, int color) {
        arrowPaint.setColor(color);
        arrowPaint.setStyle(Paint.Style.FILL);
        float L = cellSize * 0.30f;    // half length
        float hw = cellSize * 0.055f;  // half shaft width
        float hs = cellSize * 0.15f;   // head half spread
        float hl = cellSize * 0.15f;   // head length
        arrowPath.reset();
        c.save();
        c.rotate(dir * 90f, x, y);     // base glyph points UP (dir 0)
        float top = y - L, bot = y + L;
        arrowPath.moveTo(x, top);
        arrowPath.lineTo(x + hs, top + hl);
        arrowPath.lineTo(x + hw, top + hl);
        arrowPath.lineTo(x + hw, bot);
        arrowPath.lineTo(x - hw, bot);
        arrowPath.lineTo(x - hs, top + hl);
        arrowPath.close();
        c.drawPath(arrowPath, arrowPaint);
        c.restore();
        // jump-length dots trailing behind the tip
        if (len > 1) {
            arrowPaint.setColor(blend(color, Color.TRANSPARENT, 0.35f));
            int dr = GameEngine.DIRS[dir][0], dc = GameEngine.DIRS[dir][1];
            for (int k = 1; k < len; k++) {
                float f = 0.16f + 0.20f * k;
                float px = x - dc * cellSize * f;
                float py = y - dr * cellSize * f;
                c.drawCircle(px, py, cellSize * 0.04f, arrowPaint);
            }
        }
    }

    private static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int aa = a >>> 24, ba = b >>> 24;
        return (((int) (aa + (ba - aa) * t)) << 24)
             | (((int) (ar + (br - ar) * t)) << 16)
             | (((int) (ag + (bg - ag) * t)) << 8)
             |  (int) (ab + (bb - ab) * t);
    }
}
