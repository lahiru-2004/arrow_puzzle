package com.nebula.arrowsurge;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity implements GameView.GameListener {

    public static final int MAX_LEVEL = 100;

    private static final int BG = 0xFF0D1024;
    private static final int CARD = 0xFF1C2350;
    private static final int ACCENT = 0xFF7C4DFF;
    private static final int GOLD = 0xFFFFC400;

    private SharedPreferences prefs;
    private GameView gameView;
    private TextView hudLevel, hudRemaining;
    private FrameLayout root;
    private View currentScreen;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("arrow_surge", MODE_PRIVATE);
        root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        setContentView(root);
        showMenu();
    }

    // ---------------- helpers ----------------
    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private Button button(String label, int bg, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setTextSize(16);
        b.setAllCaps(false);
        b.setBackgroundColor(bg);
        b.setPadding(dp(18), dp(10), dp(18), dp(10));
        b.setOnClickListener(click);
        return b;
    }

    private void setScreen(View v) {
        if (currentScreen != null) root.removeView(currentScreen);
        currentScreen = v;
        root.addView(v, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private int unlocked() { return Math.max(1, prefs.getInt("unlocked", 1)); }
    private void unlock(int level) {
        if (level > unlocked()) prefs.edit().putInt("unlocked", Math.min(MAX_LEVEL, level)).apply();
    }
    private int starsOf(int level) { return prefs.getInt("stars_" + level, 0); }

    // ---------------- menu ----------------
    private void showMenu() {
        if (gameView != null) gameView.setListener(null);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(24), dp(48), dp(24), dp(24));

        TextView title = text("ARROW\nSURGE", 44, Color.WHITE, true);
        title.setLineSpacing(dp(4), 1f);
        col.addView(title);
        col.addView(text("Rotate • Align • Launch", 15, 0xFF9FA8DA, false));

        SpaceSpacer spacer = new SpaceSpacer(this);
        col.addView(spacer, lpWeight());

        Button play = button("▶  PLAY  (Level " + unlocked() + ")", ACCENT, v -> startGame(unlocked()));
        Button levels = button("LEVEL SELECT", CARD, v -> showLevelSelect());
        Button howto = button("HOW TO PLAY", CARD, this::showHelp);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(14);
        col.addView(play, blp);
        col.addView(levels, cloneLp(blp));
        col.addView(howto, cloneLp(blp));

        int totalStars = 0;
        for (int i = 1; i <= MAX_LEVEL; i++) totalStars += starsOf(i);
        col.addView(text(totalStars + " / " + (MAX_LEVEL * 3) + "  ★", 16, GOLD, true));

        setScreen(col);
    }

    private LinearLayout.LayoutParams lpWeight() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        return p;
    }

    private LinearLayout.LayoutParams cloneLp(LinearLayout.LayoutParams o) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(o);
        p.topMargin = o.topMargin;
        return p;
    }

    /** simple weighted empty space */
    private static class SpaceSpacer extends View {
        SpaceSpacer(android.content.Context c) { super(c); }
    }

    // ---------------- help ----------------
    private void showHelp(View v) {
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(BG);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(24), dp(32), dp(24), dp(24));

        col.addView(text("HOW TO PLAY", 26, Color.WHITE, true));
        String[] tips = {
            "1.  Every tile holds an arrow with a jump length (the dots).",
            "2.  Tap a tile to rotate its arrow 90° clockwise.",
            "3.  When an arrow's path off the board is clear of other tiles, it launches automatically!",
            "4.  Chain reactions happen when launched arrows free up others.",
            "5.  Clear every arrow to win the level. Fewer taps = more stars ★★",
            "6.  Boards grow from 4×4 up to 9×9 across 100 levels. Good luck!",
        };
        for (String s : tips) {
            TextView t = text(s, 15, 0xFFC5CAE9, false);
            t.setGravity(Gravity.NO_GRAVITY | Gravity.CENTER_VERTICAL);
            t.setPadding(dp(4), dp(10), dp(4), dp(10));
            col.addView(t);
        }
        col.addView(button("BACK", ACCENT, vv -> showMenu()));
        sc.addView(col);
        setScreen(sc);
    }

    // ---------------- level select ----------------
    private void showLevelSelect() {
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(BG);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), dp(24), dp(12), dp(24));
        col.addView(text("SELECT LEVEL", 24, Color.WHITE, true));

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(5);
        grid.setUseDefaultMargins(false);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        glp.topMargin = dp(12);

        int un = unlocked();
        for (int lvl = 1; lvl <= MAX_LEVEL; lvl++) {
            final int f = lvl;
            TextView cell = text(String.valueOf(lvl), 16, Color.WHITE, true);
            int stars = starsOf(lvl);
            StringBuilder sb = new StringBuilder(String.valueOf(lvl));
            if (stars > 0) sb.append("\n").append("★".repeat(stars));
            cell.setText(sb);
            cell.setTextSize(13);
            boolean locked = lvl > un;
            cell.setBackgroundColor(locked ? 0xFF161A38 : (lvl == un ? ACCENT : CARD));
            cell.setTextColor(locked ? 0xFF555F8A : Color.WHITE);
            GridLayout.LayoutParams p = new GridLayout.LayoutParams();
            p.width = 0;
            p.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            p.height = dp(64);
            p.setMargins(dp(5), dp(5), dp(5), dp(5));
            cell.setOnClickListener(v -> {
                if (f > unlocked()) Toast.makeText(this, "Locked — finish level " + unlocked() + " first!", Toast.LENGTH_SHORT).show();
                else startGame(f);
            });
            grid.addView(cell, p);
        }
        col.addView(grid, glp);
        col.addView(button("BACK", CARD, v -> showMenu()));
        sc.addView(col);
        setScreen(sc);
    }

    // ---------------- game ----------------
    private void startGame(int lvl) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(BG);

        LinearLayout hud = new LinearLayout(this);
        hud.setOrientation(LinearLayout.HORIZONTAL);
        hud.setGravity(Gravity.CENTER_VERTICAL);
        hud.setPadding(dp(14), dp(14), dp(14), dp(6));

        Button back = button("‹ Menu", CARD, v -> showMenu());
        hudLevel = text("LEVEL " + lvl, 18, Color.WHITE, true);
        hudRemaining = text("", 14, 0xFF9FA8DA, false);
        LinearLayout.LayoutParams w1 = new LinearLayout.LayoutParams(0, -2, 1f);
        hud.addView(back);
        hud.addView(hudLevel, w1);
        Button restart = button("↻", CARD, v -> { if (gameView != null) gameView.loadLevel(gameView.getLevel()); });
        hud.addView(restart);

        gameView = new GameView(this);
        gameView.setListener(this);
        col.addView(hud);
        col.addView(gameView, new LinearLayout.LayoutParams(-1, 0, 1f));

        setScreen(col);
        gameView.loadLevel(lvl);
    }

    @Override public void onRemainingChanged(int remaining) {
        runOnUiThread(() -> hudRemaining.setText(remaining + " left"));
    }

    @Override public void onLevelComplete(int level, int taps, int stars) {
        runOnUiThread(() -> {
            int prev = starsOf(level);
            if (stars > prev) prefs.edit().putInt("stars_" + level, stars).apply();
            unlock(level + 1);
            showWin(level, taps, stars);
        });
    }

    private void showWin(int level, int taps, int stars) {
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0xE6000000);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackgroundColor(CARD);
        card.setPadding(dp(28), dp(30), dp(28), dp(24));
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-1, -2);
        cp.gravity = Gravity.CENTER;
        cp.setMargins(dp(30), 0, dp(30), 0);

        card.addView(text("LEVEL " + level + " CLEAR!", 26, Color.WHITE, true));
        card.addView(text("★".repeat(stars) + "☆".repeat(3 - stars), 34, GOLD, true));
        card.addView(text(taps + " taps", 15, 0xFF9FA8DA, false));

        boolean finished = level >= MAX_LEVEL;
        if (!finished) {
            Button next = button("NEXT LEVEL  ›", ACCENT, v -> {
                root.removeView(overlay);
                startGame(level + 1);
            });
            card.addView(next, mt());
        } else {
            card.addView(text("🏆 YOU BEAT ALL 100 LEVELS! 🏆", 16, GOLD, true));
        }
        Button retry = button(finished ? "PLAY AGAIN" : "REPLAY", CARD, v -> {
            root.removeView(overlay);
            startGame(finished ? 1 : level);
        });
        Button menu = button("MENU", 0xFF161A38, v -> {
            root.removeView(overlay);
            showMenu();
        });
        card.addView(retry, mt());
        card.addView(menu, mt());

        overlay.addView(card, cp);
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
    }

    private LinearLayout.LayoutParams mt() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(10);
        return p;
    }
}
