package com.rudra.pyide;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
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

import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    // palette (GitHub dark)
    private static final int BG = 0xFF0D1117, BAR = 0xFF161B22, PANEL = 0xFF010409,
            BORDER = 0xFF30363D, TEXT = 0xFFC9D1D9, MUTED = 0xFF8B949E,
            ACCENT = 0xFF238636, GUTTER = 0xFF484F58, BTN = 0xFF21262D;

    private CodeEditText editor;
    private TextView gutter, output, fileLabel;
    private ScrollView codeScroll, outScroll;
    private File projectDir, currentFile;
    private Python py;
    private volatile boolean running = false;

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
                "# Welcome to PyIDE — real Python on your phone\n\n" +
                "name = \"ashu\"\nage = 19\n\n" +
                "def greet(who):\n    return f\"Hello {who}!\"\n\n" +
                "print(greet(name))\nfor i in range(3):\n    print(\"line\", i)\n");

        buildUi();
        loadFile(currentFile);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setLayoutParams(new LinearLayout.LayoutParams(-1, -1));

        root.addView(topBar());
        root.addView(divider());
        root.addView(editorArea());
        root.addView(symbolBar());
        root.addView(outputPanel());

        setContentView(root);
    }

    // ---------- top bar ----------
    private View topBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(BAR);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(10), dp(12), dp(10));

        TextView icon = new TextView(this);
        icon.setText("🐍"); // snake
        icon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-2, -2); il.rightMargin = dp(8);
        icon.setLayoutParams(il);
        bar.addView(icon);

        fileLabel = new TextView(this);
        fileLabel.setTextColor(TEXT);
        fileLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        fileLabel.setTypeface(null, Typeface.BOLD);
        fileLabel.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        bar.addView(fileLabel);

        bar.addView(iconBtn("☰", BTN, TEXT, v -> fileMenu()));      // menu
        bar.addView(runBtn());
        return bar;
    }

    private View runBtn() {
        Button b = new Button(this);
        b.setText("▶  Run"); b.setAllCaps(false); b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14); b.setTypeface(null, Typeface.BOLD);
        try { b.setStateListAnimator(null); } catch (Exception ignore) {}
        GradientDrawable g = new GradientDrawable(); g.setColor(ACCENT); g.setCornerRadius(dp(8));
        b.setBackground(g);
        b.setMinWidth(0); b.setMinimumWidth(0);
        b.setPadding(dp(16), dp(8), dp(16), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.leftMargin = dp(8);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> runCode());
        return b;
    }

    // ---------- editor area (gutter + code, nested scroll) ----------
    private View editorArea() {
        codeScroll = new ScrollView(this);
        codeScroll.setBackgroundColor(BG);
        codeScroll.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1.7f));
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
            @Override public void afterTextChanged(Editable e) { updateGutter(); }
        });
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

    // ---------- symbol bar (quick keys) ----------
    private View symbolBar() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setBackgroundColor(BAR);
        hs.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(6), dp(6), dp(6), dp(6));
        String[] syms = {"TAB", ":", "(", ")", "[", "]", "{", "}", "=", "\"", "'", "#", ".", ",", "_", "+", "-", "*", "/", "<", ">"};
        for (String s : syms) row.addView(symKey(s));
        hs.addView(row);
        return hs;
    }

    private View symKey(final String s) {
        Button b = new Button(this);
        b.setText(s.equals("TAB") ? "⇥" : s);
        b.setAllCaps(false); b.setTextColor(TEXT);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(Typeface.MONOSPACE);
        try { b.setStateListAnimator(null); } catch (Exception ignore) {}
        GradientDrawable g = new GradientDrawable(); g.setColor(BTN); g.setCornerRadius(dp(6));
        g.setStroke(dp(1), BORDER);
        b.setBackground(g);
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

    // ---------- output ----------
    private View outputPanel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout head = new LinearLayout(this);
        head.setBackgroundColor(BAR);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), dp(7), dp(10), dp(7));
        TextView t = new TextView(this);
        t.setText("OUTPUT"); t.setTextColor(MUTED); t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        t.setLetterSpacing(0.1f);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(t);
        head.addView(iconBtn("Clear", BTN, MUTED, v -> output.setText("")));
        box.addView(divider());
        box.addView(head);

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
        box.addView(outScroll);
        return box;
    }

    // ---------- run ----------
    private void runCode() {
        if (running) { toast("Already running..."); return; }
        saveCurrent();
        output.setText("");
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

    // ---------- file menu ----------
    private void fileMenu() {
        final String[] items = {"📄  New file", "📂  Open file", "💾  Save",
                "✏️  Rename", "🗑️  Delete"};
        new AlertDialog.Builder(this).setTitle(currentFile.getName())
                .setItems(items, (d, w) -> {
                    switch (w) {
                        case 0: newFile(); break;
                        case 1: openFile(); break;
                        case 2: saveCurrent(); toast("Saved"); break;
                        case 3: renameFile(); break;
                        case 4: deleteFile(); break;
                    }
                }).show();
    }

    private void loadFile(File f) {
        currentFile = f;
        editor.setText(readFile(f));
        editor.highlightNow();
        updateGutter();
        fileLabel.setText(f.getName());
    }

    private void saveCurrent() {
        if (currentFile != null) writeFile(currentFile, editor.getText().toString());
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

    private void openFile() {
        List<String> names = new ArrayList<>();
        File[] fs = projectDir.listFiles();
        if (fs != null) for (File f : fs) if (f.isFile()) names.add(f.getName());
        if (names.isEmpty()) { toast("No files"); return; }
        final String[] arr = names.toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("Open file")
                .setItems(arr, (d, w) -> { saveCurrent(); loadFile(new File(projectDir, arr[w])); }).show();
    }

    private void renameFile() {
        final EditText in = dialogInput(currentFile.getName());
        in.setText(currentFile.getName());
        new AlertDialog.Builder(this).setTitle("Rename").setView(in)
                .setPositiveButton("Rename", (d, w) -> {
                    String name = in.getText().toString().trim();
                    if (name.isEmpty()) return;
                    File nf = new File(projectDir, name);
                    saveCurrent();
                    if (currentFile.renameTo(nf)) loadFile(nf);
                }).setNegativeButton("Cancel", null).show();
    }

    private void deleteFile() {
        new AlertDialog.Builder(this).setMessage("Delete " + currentFile.getName() + "?")
                .setPositiveButton("Delete", (d, w) -> {
                    currentFile.delete();
                    File[] fs = projectDir.listFiles();
                    File next = null;
                    if (fs != null) for (File f : fs) if (f.isFile()) { next = f; break; }
                    if (next == null) { next = new File(projectDir, "main.py"); writeFile(next, ""); }
                    loadFile(next);
                    toast("Deleted");
                }).setNegativeButton("Cancel", null).show();
    }

    private EditText dialogInput(String hint) {
        EditText in = new EditText(this);
        in.setHint(hint);
        in.setTextColor(0xFF111111);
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
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        try { b.setStateListAnimator(null); } catch (Exception ignore) {}
        GradientDrawable g = new GradientDrawable(); g.setColor(bg); g.setCornerRadius(dp(8));
        g.setStroke(dp(1), BORDER);
        b.setBackground(g);
        b.setMinWidth(0); b.setMinimumWidth(0);
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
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
