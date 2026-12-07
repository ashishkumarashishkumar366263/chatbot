package com.rudra.pyide;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.util.AttributeSet;

import androidx.appcompat.widget.AppCompatEditText;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Simple Python syntax highlighter on an EditText (keywords/strings/comments/numbers).
public class CodeEditText extends AppCompatEditText {

    private static final Pattern P_KEY = Pattern.compile(
            "\\b(False|None|True|and|as|assert|async|await|break|class|continue|def|del|elif|else|" +
            "except|finally|for|from|global|if|import|in|is|lambda|nonlocal|not|or|pass|raise|return|" +
            "try|while|with|yield|print|self|range|len|str|int|float|bool|list|dict|set|tuple|input|" +
            "open|map|filter|enumerate|zip|type|isinstance|super|property|staticmethod|classmethod)\\b");
    private static final Pattern P_NUM = Pattern.compile("\\b\\d+(\\.\\d+)?\\b");
    private static final Pattern P_STR = Pattern.compile(
            "\"\"\"[\\s\\S]*?\"\"\"|'''[\\s\\S]*?'''|\"[^\"\\n]*\"|'[^'\\n]*'");
    private static final Pattern P_COM = Pattern.compile("#[^\\n]*");
    private static final Pattern P_DEF = Pattern.compile("(?<=\\bdef\\s)\\w+|(?<=\\bclass\\s)\\w+");

    private final int cKey = 0xFFFF7B72; // red-pink
    private final int cNum = 0xFF79C0FF; // blue
    private final int cStr = 0xFFA5D6FF; // light blue
    private final int cCom = 0xFF8B949E; // grey
    private final int cDef = 0xFFD2A8FF; // purple

    private final Handler h = new Handler(Looper.getMainLooper());
    private Runnable task;
    private boolean highlighting = false;

    public interface CursorListener { void onCursor(int selStart); }
    private CursorListener cursorListener;
    public void setCursorListener(CursorListener l) { this.cursorListener = l; }

    @Override
    protected void onSelectionChanged(int selStart, int selEnd) {
        super.onSelectionChanged(selStart, selEnd);
        if (cursorListener != null) cursorListener.onCursor(selStart);
    }

    public CodeEditText(Context c) { super(c); init(); }
    public CodeEditText(Context c, AttributeSet a) { super(c, a); init(); }

    private void init() {
        setTypeface(Typeface.MONOSPACE);
        setHorizontallyScrolling(true);
        addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable e) {
                if (highlighting) return;
                if (task != null) h.removeCallbacks(task);
                task = () -> highlight(getText());
                h.postDelayed(task, 120);
            }
        });
    }

    public void highlightNow() { highlight(getText()); }

    private void highlight(Editable e) {
        if (e == null) return;
        highlighting = true;
        try {
            ForegroundColorSpan[] old = e.getSpans(0, e.length(), ForegroundColorSpan.class);
            for (ForegroundColorSpan sp : old) e.removeSpan(sp);
            apply(e, P_NUM, cNum);
            apply(e, P_KEY, cKey);
            apply(e, P_DEF, cDef);
            apply(e, P_STR, cStr);   // strings override keywords inside them
            apply(e, P_COM, cCom);   // comments override everything
        } catch (Exception ignore) {
        } finally {
            highlighting = false;
        }
    }

    private void apply(Editable e, Pattern p, int color) {
        Matcher m = p.matcher(e);
        while (m.find()) {
            e.setSpan(new ForegroundColorSpan(color), m.start(), m.end(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }
}
