package dev.freefall;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Bundle;
import android.speech.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.util.*;

public class Assistant extends AccessibilityService implements RecognitionListener {
    private LinearLayout bar;
    private Button run, cancel;
    private SpeechRecognizer speech;
    private WindowManager wm;
    private String pending;
    private int window;
    private boolean listening;
    private final Runnable expire = () -> reset("Expired");

    protected void onServiceConnected() {
        if (bar != null) return;
        wm = getSystemService(WindowManager.class);
        bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        run = new Button(this);
        run.setMaxWidth((int)(220 * getResources().getDisplayMetrics().density));
        run.setAllCaps(false);
        run.setBackgroundColor(0xff3543ac);
        run.setTextColor(0xffffffff);
        cancel = new Button(this);
        cancel.setText("Cancel");
        bar.addView(run);
        bar.addView(cancel);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-2,-2,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        run.setOnLongClickListener(v -> {
            lp.gravity = ((lp.gravity & Gravity.HORIZONTAL_GRAVITY_MASK)==Gravity.RIGHT ? Gravity.START : Gravity.END) | Gravity.CENTER_VERTICAL;
            wm.updateViewLayout(bar,lp);
            return true;
        });
        cancel.setOnClickListener(v -> reset("Freefall"));
        run.setOnClickListener(v -> {
            if (pending == null) listen();
            else reset(execute(pending) ? "Done" : "No unique target or screen changed");
        });
        reset("Freefall");
        wm.addView(bar,lp);
    }

    private void reset(String message) {
        listening = false;
        pending = null;
        if (speech != null) { speech.destroy(); speech = null; }
        bar.removeCallbacks(expire);
        cancel.setVisibility(View.GONE);
        run.setEnabled(true);
        run.setText("🎙  " + message);
    }

    private void listen() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0) {
            reset("Allow microphone in Freefall"); return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            reset("No speech service"); return;
        }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) { reset("No active screen"); return; }
        window = root.getWindowId();
        listening = true;
        cancel.setVisibility(View.VISIBLE);
        run.setEnabled(false);
        run.setText("Listening…");
        speech = SpeechRecognizer.createSpeechRecognizer(this);
        speech.setRecognitionListener(this);
        speech.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"en-US"));
        bar.postDelayed(expire,20000);
    }

    public void onResults(Bundle data) {
        if (!listening) return;
        listening = false;
        List<String> choices = data.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (choices == null || choices.isEmpty()) { reset("Try again"); return; }
        String cmd = choices.get(0).trim().toLowerCase(Locale.ROOT).replaceFirst("[.!?]+$", "");
        if (!cmd.matches("back|home|recents|scroll (up|down)|(tap|click) .+")) {
            reset("Try ‘tap’ + label"); return;
        }
        pending = cmd;
        run.setText("Run: " + cmd);
        run.setEnabled(true);
    }

    private boolean execute(String cmd) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || root.getWindowId()!=window) return false;
        switch (cmd) {
            case "home": return performGlobalAction(GLOBAL_ACTION_HOME);
            case "back": return performGlobalAction(GLOBAL_ACTION_BACK);
            case "recents": return performGlobalAction(GLOBAL_ACTION_RECENTS);
        }
        boolean scroll = cmd.startsWith("scroll ");
        String label = cmd.substring(cmd.indexOf(' ')+1);
        Set<AccessibilityNodeInfo> matches = new HashSet<>();
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        queue.add(root);
        int budget = 500;
        while (!queue.isEmpty()) {
            AccessibilityNodeInfo node = queue.remove();
            if (node.isPassword()) continue;
            if (node.isVisibleToUser() && node.isEnabled()) {
                if (scroll && node.isScrollable()) matches.add(node);
                if (!scroll && (label.equalsIgnoreCase(Objects.toString(node.getText(),"")) ||
                        label.equalsIgnoreCase(Objects.toString(node.getContentDescription(),"")))) {
                    AccessibilityNodeInfo target = node;
                    for (int i=0; target!=null && i<8; i++,target=target.getParent()) {
                        if (target.isClickable()) { matches.add(target); break; }
                    }
                }
            }
            if (matches.size()>1) return false;
            for (int i=0; i<node.getChildCount(); i++) {
                if (--budget<0) return false;
                AccessibilityNodeInfo child = node.getChild(i);
                if (child!=null) queue.add(child);
            }
        }
        if (matches.size()!=1) return false;
        AccessibilityNodeInfo target = matches.iterator().next();
        int action = !scroll ? AccessibilityNodeInfo.ACTION_CLICK : label.equals("down") ?
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
        return target.isEnabled() && target.isVisibleToUser() && target.performAction(action);
    }

    public void onInterrupt() { if (bar!=null) reset("Freefall"); }
    public void onDestroy() {
        if (bar!=null) { reset("Freefall"); wm.removeView(bar); }
        super.onDestroy();
    }
    public void onError(int error) { if (listening) reset("Speech error " + error); }
    public void onAccessibilityEvent(AccessibilityEvent e) {}
    public void onReadyForSpeech(Bundle b) {}
    public void onBeginningOfSpeech() {}
    public void onRmsChanged(float f) {}
    public void onBufferReceived(byte[] b) {}
    public void onEndOfSpeech() {}
    public void onPartialResults(Bundle b) {}
    public void onEvent(int i, Bundle b) {}
}
