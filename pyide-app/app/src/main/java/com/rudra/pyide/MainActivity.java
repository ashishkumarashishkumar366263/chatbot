package com.rudra.pyide;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.chaquo.python.PyObject;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private EditText editor;
    private TextView output, fileLabel;
    private ScrollView outScroll;
    private File projectDir, currentFile;
    private Python py;
    private volatile boolean running = false;

    // Python se output live aata hai is callback se
    public interface Appender { void add(String s); }
    public static class Out {
        private final Appender a;
        public Out(Appender a) { this.a = a; }
        public void append(String s) { a.add(s); }  // Python isko call karta hai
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
                "# PyIDE - Python chalta hai!\nprint(\"Hello from Python\")\nfor i in range(3):\n    print(\"i =\", i)\n");

        buildUi();
        loadFile(currentFile);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0a0a0a"));
        root.setLayoutParams(new LinearLayout.LayoutParams(-1, -1));

        // Toolbar
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(Color.parseColor("#111111"));
        bar.setPadding(dp(8), dp(8), dp(8), dp(8));
        bar.setGravity(Gravity.CENTER_VERTICAL);
        fileLabel = new TextView(this);
        fileLabel.setTextColor(Color.parseColor("#cccccc"));
        fileLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        fileLabel.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        bar.addView(fileLabel);
        bar.addView(tbBtn("New", "#333333", v -> newFile()));
        bar.addView(tbBtn("Open", "#333333", v -> openFile()));
        bar.addView(tbBtn("Save", "#1976d2", v -> { saveCurrent(); toast("Saved"); }));
        bar.addView(tbBtn("▶ Run", "#4caf50", v -> runCode()));
        root.addView(bar);

        // Editor
        editor = new EditText(this);
        editor.setBackgroundColor(Color.parseColor("#0d0d0d"));
        editor.setTextColor(Color.parseColor("#e0e0e0"));
        editor.setTypeface(Typeface.MONOSPACE);
        editor.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        editor.setGravity(Gravity.TOP | Gravity.START);
        editor.setPadding(dp(12), dp(12), dp(12), dp(12));
        editor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setHorizontallyScrolling(false);
        editor.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 2f));
        root.addView(editor);

        // Output label
        TextView ol = new TextView(this);
        ol.setText("OUTPUT");
        ol.setTextColor(Color.parseColor("#888888"));
        ol.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        ol.setBackgroundColor(Color.parseColor("#111111"));
        ol.setPadding(dp(12), dp(6), dp(12), dp(6));
        root.addView(ol);

        outScroll = new ScrollView(this);
        outScroll.setBackgroundColor(Color.parseColor("#000000"));
        outScroll.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
        output = new TextView(this);
        output.setTextColor(Color.parseColor("#00e676"));
        output.setTypeface(Typeface.MONOSPACE);
        output.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        output.setPadding(dp(12), dp(10), dp(12), dp(10));
        output.setTextIsSelectable(true);
        outScroll.addView(output);
        root.addView(outScroll);

        setContentView(root);
    }

    private void runCode() {
        if (running) { toast("Already running..."); return; }
        saveCurrent();
        output.setText("");
        running = true;
        appendOut("▶ Running " + currentFile.getName() + "...\n\n");
        final String code = editor.getText().toString();
        new Thread(() -> {
            try {
                Out cb = new Out(s -> runOnUiThread(() -> appendOut(s)));
                py.getModule("runner").callAttr("run_code", code, cb);
            } catch (Throwable t) {
                runOnUiThread(() -> appendOut("\n[ENGINE ERROR] " + t + "\n"));
            }
            running = false;
            runOnUiThread(() -> appendOut("\n── finished ──\n"));
        }).start();
    }

    private void appendOut(String s) {
        output.append(s);
        outScroll.post(() -> outScroll.fullScroll(View.FOCUS_DOWN));
    }

    // ---------- files ----------
    private void loadFile(File f) {
        currentFile = f;
        editor.setText(readFile(f));
        fileLabel.setText(f.getName());
    }

    private void saveCurrent() {
        if (currentFile != null) writeFile(currentFile, editor.getText().toString());
    }

    private void newFile() {
        final EditText in = new EditText(this);
        in.setHint("filename.py");
        new AlertDialog.Builder(this).setTitle("New file")
                .setView(in)
                .setPositiveButton("Create", (d, w) -> {
                    String name = in.getText().toString().trim();
                    if (name.isEmpty()) return;
                    if (!name.endsWith(".py")) name += ".py";
                    File f = new File(projectDir, name);
                    writeFile(f, "");
                    saveCurrent();
                    loadFile(f);
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void openFile() {
        List<String> names = new ArrayList<>();
        File[] fs = projectDir.listFiles();
        if (fs != null) for (File f : fs) if (f.isFile()) names.add(f.getName());
        if (names.isEmpty()) { toast("Koi file nahi"); return; }
        final String[] arr = names.toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("Open file")
                .setItems(arr, (d, which) -> { saveCurrent(); loadFile(new File(projectDir, arr[which])); })
                .show();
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
    private Button tbBtn(String text, String color, View.OnClickListener cl) {
        Button b = new Button(this);
        b.setText(text); b.setAllCaps(false); b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setTypeface(null, Typeface.BOLD);
        try { b.setStateListAnimator(null); } catch (Exception ignore) {}
        GradientDrawable g = new GradientDrawable(); g.setColor(Color.parseColor(color)); g.setCornerRadius(dp(6));
        b.setBackground(g);
        b.setMinWidth(0); b.setMinimumWidth(0);
        b.setPadding(dp(12), dp(6), dp(12), dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.leftMargin = dp(6);
        b.setLayoutParams(lp);
        b.setOnClickListener(cl);
        return b;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private void toast(String m) { Toast.makeText(this, m, Toast.LENGTH_SHORT).show(); }

    @Override
    protected void onPause() { super.onPause(); saveCurrent(); }
}
