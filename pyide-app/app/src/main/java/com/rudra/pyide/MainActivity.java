package com.rudra.pyide;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.drawerlayout.widget.DrawerLayout;

import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final int BG = 0xFF0D1117, BAR = 0xFF161B22, PANEL = 0xFF010409,
            BORDER = 0xFF30363D, TEXT = 0xFFC9D1D9, MUTED = 0xFF8B949E,
            ACCENT = 0xFF238636, GUTTER = 0xFF484F58, BTN = 0xFF21262D, DRAWER_BG = 0xFF0D1117;

    private DrawerLayout drawer;
    private LinearLayout drawerList, outputBox, suggestStrip;
    private CodeEditText editor;
    private TextView gutter, output, fileLabel, statusText;
    private ScrollView codeScroll, outScroll;
    private File projectDir, currentFile;
    private Python py;
    private volatile boolean running = false;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private Runnable saveTask, acTask;

    public interface Appender { void add(String s); }
    public static class Out {
        private final Appender a;
        public Out(Appender a) { this.a = a; }
        public void append(String s) { a.add(s); }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Python.isStarted()) Python.start(new AndroidPlatform(this));
        py = Python.getInstance();

        projectDir = new File(getFilesDir(), "scripts");
        if (!projectDir.exists()) projectDir.mkdirs();
        currentFile = new File(projectDir, "main.py");
        if (!currentFile.exists()) writeFile(currentFile,
                "# Welcome to PyIDE\n\nimport math\n\nname = \"ashu\"\n\n" +
                "def greet(who):\n    return f\"Hello {who}!\"\n\n" +
                "print(greet(name))\nprint(math.sqrt(16))\n");

        buildUi();
        loadFile(currentFile);
    }

    private void buildUi() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackgroundColor(BG);

        content.addView(topBar());
        content.addView(divider());
        content.addView(editorArea());        // weight 1 -> full height
        content.addView(suggestStrip());       // autocomplete strip (gone when empty)
        content.addView(symbolBar());
        content.addView(statusBar());
        content.addView(outputPanel());        // gone until Run

        drawer = new DrawerLayout(this);
        drawer.addView(content, new DrawerLayout.LayoutParams(-1, -1));

        DrawerLayout.LayoutParams dlp = new DrawerLayout.LayoutParams(dp(290), -1);
        dlp.gravity = Gravity.START;
        LinearLayout panel = drawerPanel();
        panel.setLayoutParams(dlp);
        drawer.addView(panel);

        setContentView(drawer);
    }

    // ---------- top bar ----------
    private View topBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(BAR);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), dp(10), dp(12), dp(10));

        bar.addView(iconBtn("☰", BTN, TEXT, v -> drawer.openDrawer(Gravity.START)));

        fileLabel = new TextView(this);
        fileLabel.setTextColor(TEXT);
        fileLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        fileLabel.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(0, -2, 1f);
        fl.leftMargin = dp(12);
        fileLabel.setLayoutParams(fl);
        bar.addView(fileLabel);

        Button run = new Button(this);
        run.setText("▶  Run"); run.setAllCaps(false); run.setTextColor(Color.WHITE);
        run.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14); run.setTypeface(null, Typeface.BOLD);
        try { run.setStateListAnimator(null); } catch (Exception ignore) {}
        GradientDrawable g = new GradientDrawable(); g.setColor(ACCENT); g.setCornerRadius(dp(8));
        run.setBackground(g);
        run.setMinWidth(0); run.setMinimumWidth(0);
        run.setPadding(dp(16), dp(8), dp(16), dp(8));
        run.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        run.setOnClickListener(v -> runCode());
        bar.addView(run);
        return bar;
    }

    // ---------- editor ----------
    private View editorArea() {
        codeScroll = new ScrollView(this);
        codeScroll.setBackgroundColor(BG);
        codeScroll.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
        codeScroll.setFillViewport(true);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutParams(new ScrollView.LayoutParams(-1, -2));

        gutter = new TextView(this);
        gutter.setTypeface(Typeface.MONOSPACE);
        gutter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        gutter.setTextColor(GUTTER);
        gutter.setGravity(Gravity.END);
        gutter.setPadding(dp(10), dp(10), dp(8), dp(10));
        gutter.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setFillViewport(true);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));

        editor = new CodeEditText(this);
        editor.setBackgroundColor(0);
        editor.setTextColor(TEXT);
        editor.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        editor.setGravity(Gravity.TOP | Gravity.START);
        editor.setPadding(dp(4), dp(10), dp(16), dp(10));
        editor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setLayoutParams(new HorizontalScrollView.LayoutParams(-2, -2));
        editor.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable e) {
                updateGutter();
                scheduleAutoSave();
                scheduleAutocomplete();
            }
        });
        editor.setCursorListener(sel -> { updateStatus(sel); });
        hs.addView(editor);

        row.addView(gutter);
        row.addView(hs);
        codeScroll.addView(row);
        return codeScroll;
    }

    private void updateGutter() {
        CharSequence t = editor.getText();
        int lines = 1;
        for (int i = 0; i < t.length(); i++) if (t.charAt(i) == '\n') lines++;
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= lines; i++) { sb.append(i); if (i < lines) sb.append('\n'); }
        gutter.setText(sb);
    }

    // ---------- autocomplete (Jedi) ----------
    private View suggestStrip() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setBackgroundColor(PANEL);
        hs.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        suggestStrip = new LinearLayout(this);
        suggestStrip.setPadding(dp(6), dp(5), dp(6), dp(5));
        hs.addView(suggestStrip);
        hs.setVisibility(View.GONE);
        suggestStrip.setTag(hs); // wrapper reference
        return hs;
    }

    private void scheduleAutocomplete() {
        if (acTask != null) h.removeCallbacks(acTask);
        acTask = this::runAutocomplete;
        h.postDelayed(acTask, 280);
    }

    private void runAutocomplete() {
        final int pos = editor.getSelectionStart();
        final String src = editor.getText().toString();
        if (pos <= 0) { hideSuggest(); return; }
        char prev = src.charAt(pos - 1);
        if (!(Character.isLetterOrDigit(prev) || prev == '_' || prev == '.')) { hideSuggest(); return; }
        // line/col (jedi: 1-based line, 0-based col)
        int line = 1, lineStart = 0;
        for (int i = 0; i < pos; i++) if (src.charAt(i) == '\n') { line++; lineStart = i + 1; }
        final int col = pos - lineStart;
        final int fline = line;
        exec.submit(() -> {
            String res = "";
            try {
                res = py.getModule("complete").callAttr("complete", src, fline, col).toString();
            } catch (Throwable ignore) {}
            final String fres = res;
            runOnUiThread(() -> showSuggest(fres));
        });
    }

    private void showSuggest(String res) {
        suggestStrip.removeAllViews();
        View wrapper = (View) suggestStrip.getTag();
        if (res == null || res.trim().isEmpty()) { wrapper.setVisibility(View.GONE); return; }
        String[] lines = res.split("\n");
        int shown = 0;
        for (String ln : lines) {
            if (ln.trim().isEmpty()) continue;
            String[] parts = ln.split("\u0001", -1);
            final String name = parts[0];
            final String suffix = parts.length > 1 ? parts[1] : "";
            suggestStrip.addView(suggestChip(name, suffix));
            shown++;
        }
        wrapper.setVisibility(shown > 0 ? View.VISIBLE : View.GONE);
    }

    private void hideSuggest() {
        if (suggestStrip == null) return;
        suggestStrip.removeAllViews();
        ((View) suggestStrip.getTag()).setVisibility(View.GONE);
    }

    private View suggestChip(String name, final String suffix) {
        Button b = new Button(this);
        b.setText(name); b.setAllCaps(false); b.setTextColor(0xFF79C0FF);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTypeface(Typeface.MONOSPACE);
        try { b.setStateListAnimator(null); } catch (Exception ignore) {}
        GradientDrawable g = new GradientDrawable(); g.setColor(BTN); g.setCornerRadius(dp(6));
        g.setStroke(dp(1), BORDER);
        b.setBackground(g);
        b.setMinWidth(0); b.setMinimumWidth(0);
        b.setPadding(dp(12), dp(5), dp(12), dp(5));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.rightMargin = dp(6);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> {
            int pos = editor.getSelectionStart();
            if (!suffix.isEmpty()) {
                editor.getText().insert(pos, suffix);
                editor.setSelection(pos + suffix.length());
            }
            hideSuggest();
        });
        return b;
    }

    // ---------- symbol bar ----------
    private View symbolBar() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setBackgroundColor(BAR);
        hs.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(6), dp(6), dp(6), dp(6));
        String[] syms = {"TAB", ":", "(", ")", "[", "]", "{", "}", "=", "\"", "'", "#", ".", ",", "_", "+", "-", "*", "/"};
        for (String s : syms) row.addView(symKey(s));
        hs.addView(row);
        return hs;
    }

    private View symKey(final String s) {
        Button b = new Button(this);
        b.setText(s.equals("TAB") ? "⇥" : s);
        b.setAllCaps(false); b.setTextColor(TEXT);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15); b.setTypeface(Typeface.MONOSPACE);
        try { b.setStateListAnimator(null); } catch (Exception ignore) {}
        GradientDrawable g = new GradientDrawable(); g.setColor(BTN); g.setCornerRadius(dp(6));
        g.setStroke(dp(1), BORDER); b.setBackground(g);
        b.setMinWidth(dp(42)); b.setMinimumWidth(dp(42));
        b.setPadding(dp(4), dp(4), dp(4), dp(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.rightMargin = dp(6);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> insertAtCursor(s.equals("TAB") ? "    " : s));
        return b;
    }

    private void insertAtCursor(String s) {
        int start = Math.max(0, editor.getSelectionStart());
        int end = Math.max(start, editor.getSelectionEnd());
        editor.getText().replace(start, end, s);
        editor.setSelection(start + s.length());
    }

    // ---------- status bar ----------
    private View statusBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(BAR);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(5), dp(14), dp(5));
        statusText = new TextView(this);
        statusText.setTextColor(MUTED);
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        statusText.setText("Ln 1, Col 1");
        statusText.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        TextView lang = new TextView(this);
        lang.setTextColor(MUTED); lang.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        lang.setText("Python  ·  UTF-8");
        bar.addView(statusText);
        bar.addView(lang);
        return bar;
    }

    private void updateStatus(int sel) {
        if (statusText == null) return;
        CharSequence t = editor.getText();
        if (sel > t.length()) sel = t.length();
        int line = 1, lineStart = 0;
        for (int i = 0; i < sel; i++) if (t.charAt(i) == '\n') { line++; lineStart = i + 1; }
        statusText.setText("Ln " + line + ", Col " + (sel - lineStart + 1));
    }

    // ---------- output (hidden until run) ----------
    private View outputPanel() {
        outputBox = new LinearLayout(this);
        outputBox.setOrientation(LinearLayout.VERTICAL);
        outputBox.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1.1f));
        outputBox.setVisibility(View.GONE);

        LinearLayout head = new LinearLayout(this);
        head.setBackgroundColor(BAR);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), dp(6), dp(8), dp(6));
        TextView t = new TextView(this);
        t.setText("OUTPUT"); t.setTextColor(MUTED); t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        t.setLetterSpacing(0.1f);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(t);
        head.addView(iconBtn("Clear", BTN, MUTED, v -> output.setText("")));
        head.addView(iconBtn("✕", BTN, MUTED, v -> outputBox.setVisibility(View.GONE)));
        outputBox.addView(divider());
        outputBox.addView(head);

        outScroll = new ScrollView(this);
        outScroll.setBackgroundColor(PANEL);
        outScroll.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
        output = new TextView(this);
        output.setTextColor(0xFFADBAC7);
        output.setTypeface(Typeface.MONOSPACE);
        output.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        output.setPadding(dp(14), dp(10), dp(14), dp(14));
        output.setTextIsSelectable(true);
        outScroll.addView(output);
        outputBox.addView(outScroll);
        return outputBox;
    }

    private void runCode() {
        if (running) { toast("Already running..."); return; }
        saveCurrent();
        output.setText("");
        outputBox.setVisibility(View.VISIBLE);
        running = true;
        appendOut("▶ Running " + currentFile.getName() + "\n\n");
        final String code = editor.getText().toString();
        new Thread(() -> {
            try {
                Out cb = new Out(s -> runOnUiThread(() -> appendOut(s)));
                py.getModule("runner").callAttr("run_code", code, cb);
            } catch (Throwable t) {
                runOnUiThread(() -> appendOut("\n[ENGINE ERROR] " + t + "\n"));
            }
            running = false;
            runOnUiThread(() -> appendOut("\n─── finished ───\n"));
        }).start();
    }

    private void appendOut(String s) {
        output.append(s);
        outScroll.post(() -> outScroll.fullScroll(View.FOCUS_DOWN));
    }

    // ---------- file drawer ----------
    private LinearLayout drawerPanel() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setBackgroundColor(DRAWER_BG);

        LinearLayout head = new LinearLayout(this);
        head.setBackgroundColor(BAR);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), dp(16), dp(10), dp(16));
        TextView ht = new TextView(this);
        ht.setText("FILES"); ht.setTextColor(TEXT); ht.setTypeface(null, Typeface.BOLD);
        ht.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14); ht.setLetterSpacing(0.1f);
        ht.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(ht);
        head.addView(iconBtn("+ New", ACCENT, Color.WHITE, v -> newFile()));
        p.addView(head);

        ScrollView sc = new ScrollView(this);
        sc.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
        drawerList = new LinearLayout(this);
        drawerList.setOrientation(LinearLayout.VERTICAL);
        drawerList.setPadding(dp(6), dp(6), dp(6), dp(6));
        sc.addView(drawerList);
        p.addView(sc);
        return p;
    }

    private void refreshDrawer() {
        if (drawerList == null) return;
        drawerList.removeAllViews();
        File[] fs = projectDir.listFiles();
        if (fs != null) {
            java.util.Arrays.sort(fs, (a, c) -> a.getName().compareToIgnoreCase(c.getName()));
            for (final File f : fs) {
                if (!f.isFile()) continue;
                drawerList.addView(fileRow(f));
            }
        }
    }

    private View fileRow(final File f) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(12), dp(10), dp(12));
        boolean sel = f.equals(currentFile);
        GradientDrawable g = new GradientDrawable();
        g.setColor(sel ? 0xFF1F2937 : 0);
        g.setCornerRadius(dp(8));
        row.setBackground(g);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2); rlp.bottomMargin = dp(2);
        row.setLayoutParams(rlp);

        TextView ic = new TextView(this);
        ic.setText(f.getName().endsWith(".py") ? "🐍" : "📄");
        ic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-2, -2); il.rightMargin = dp(10);
        ic.setLayoutParams(il);
        TextView name = new TextView(this);
        name.setText(f.getName());
        name.setTextColor(sel ? Color.WHITE : TEXT);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        name.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        TextView more = new TextView(this);
        more.setText("⋯"); more.setTextColor(MUTED);
        more.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        more.setPadding(dp(10), 0, dp(6), 0);
        more.setOnClickListener(v -> fileOptions(f));

        row.addView(ic); row.addView(name); row.addView(more);
        row.setOnClickListener(v -> { saveCurrent(); loadFile(f); drawer.closeDrawers(); });
        return row;
    }

    private void fileOptions(final File f) {
        new AlertDialog.Builder(this).setTitle(f.getName())
                .setItems(new String[]{"Rename", "Delete"}, (d, w) -> {
                    if (w == 0) renameFile(f); else deleteFile(f);
                }).show();
    }

    // ---------- file ops ----------
    private void loadFile(File f) {
        currentFile = f;
        editor.setText(readFile(f));
        editor.highlightNow();
        updateGutter();
        updateStatus(0);
        fileLabel.setText(f.getName());
        refreshDrawer();
    }

    private void saveCurrent() {
        if (currentFile != null) writeFile(currentFile, editor.getText().toString());
    }

    private void scheduleAutoSave() {
        if (saveTask != null) h.removeCallbacks(saveTask);
        saveTask = this::saveCurrent;
        h.postDelayed(saveTask, 600);
    }

    private void newFile() {
        final EditText in = dialogInput("filename.py");
        new AlertDialog.Builder(this).setTitle("New file").setView(in)
                .setPositiveButton("Create", (d, w) -> {
                    String name = in.getText().toString().trim();
                    if (name.isEmpty()) return;
                    if (!name.contains(".")) name += ".py";
                    File f = new File(projectDir, name);
                    writeFile(f, "");
                    saveCurrent();
                    loadFile(f);
                }).setNegativeButton("Cancel", null).show();
    }

    private void renameFile(final File f) {
        final EditText in = dialogInput(f.getName());
        in.setText(f.getName());
        new AlertDialog.Builder(this).setTitle("Rename").setView(in)
                .setPositiveButton("Rename", (d, w) -> {
                    String name = in.getText().toString().trim();
                    if (name.isEmpty()) return;
                    File nf = new File(projectDir, name);
                    if (f.equals(currentFile)) saveCurrent();
                    if (f.renameTo(nf)) { if (f.equals(currentFile) || true) loadFile(nf); }
                }).setNegativeButton("Cancel", null).show();
    }

    private void deleteFile(final File f) {
        new AlertDialog.Builder(this).setMessage("Delete " + f.getName() + "?")
                .setPositiveButton("Delete", (d, w) -> {
                    f.delete();
                    File[] fs = projectDir.listFiles();
                    File next = null;
                    if (fs != null) for (File x : fs) if (x.isFile()) { next = x; break; }
                    if (next == null) { next = new File(projectDir, "main.py"); writeFile(next, ""); }
                    loadFile(next);
                    toast("Deleted");
                }).setNegativeButton("Cancel", null).show();
    }

    private EditText dialogInput(String hint) {
        EditText in = new EditText(this);
        in.setHint(hint); in.setTextColor(0xFF111111);
        return in;
    }

    private String readFile(File f) {
        try {
            byte[] data = new byte[(int) f.length()];
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            int r = in.read(data); in.close();
            return r > 0 ? new String(data, 0, r, "UTF-8") : "";
        } catch (Exception e) { return ""; }
    }

    private void writeFile(File f, String content) {
        try {
            FileOutputStream out = new FileOutputStream(f);
            out.write(content.getBytes("UTF-8"));
            out.close();
        } catch (Exception ignore) {}
    }

    // ---------- helpers ----------
    private View iconBtn(String text, int bg, int fg, View.OnClickListener cl) {
        Button b = new Button(this);
        b.setText(text); b.setAllCaps(false); b.setTextColor(fg);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        try { b.setStateListAnimator(null); } catch (Exception ignore) {}
        GradientDrawable g = new GradientDrawable(); g.setColor(bg); g.setCornerRadius(dp(8));
        g.setStroke(dp(1), BORDER); b.setBackground(g);
        b.setMinWidth(0); b.setMinimumWidth(0);
        b.setPadding(dp(12), dp(7), dp(12), dp(7));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.leftMargin = dp(8);
        b.setLayoutParams(lp);
        b.setOnClickListener(cl);
        return b;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(BORDER);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(1)));
        return v;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private void toast(String m) { Toast.makeText(this, m, Toast.LENGTH_SHORT).show(); }

    @Override
    protected void onPause() { super.onPause(); saveCurrent(); }
}
