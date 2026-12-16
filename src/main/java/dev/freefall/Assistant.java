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

    private Planner session;
    private String task, history, app;
    private int steps, width, height;
    private View marker;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        boolean armed;
        public void run() {
            if (session!=null && session!=Planner.active) reset("Stopped");
            boolean ready = Planner.active!=null;
            if (armed!=ready && session==null && !listening && pending==null) {
                armed=ready;
                run.setText(ready ? "Start AI" : "🎙 Freefall");
            }
            handler.postDelayed(this,400);
        }
    };

    private boolean sameScreen() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        return root!=null && root.getWindowId()==window && app.equals(String.valueOf(root.getPackageName()))
            && getSystemService(android.os.PowerManager.class).isInteractive()
            && !getSystemService(android.app.KeyguardManager.class).isKeyguardLocked();
    }

    private void begin() {
        if (Planner.active==null || android.os.Build.VERSION.SDK_INT<30) { listen(); return; }
        session=Planner.active;
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if (root==null || getPackageName().contentEquals(String.valueOf(root.getPackageName()))) {
            session=null; run.setText("Open target app first"); return;
        }
        app=String.valueOf(root.getPackageName());
        history="";
        steps=0;
        window=root.getWindowId();
        task=session.goal;
        if (task.isEmpty()) listen(); else plan();
    }

    private boolean valid(Planner p) { return session==p && Planner.active==p; }

    @android.annotation.TargetApi(30)
    private void plan() {
        Planner p=session;
        if (!valid(p) || !sameScreen()) { reset("Screen changed"); return; }
        if (steps>=8) { reset("Step limit"); return; }
        bar.removeCallbacks(expire);
        bar.postDelayed(expire,60000);
        run.setEnabled(false);
        run.setText(p.provider+" • "+(steps+1)+"/8");
        cancel.setVisibility(View.VISIBLE);
        String goal=task, previous=history;
        takeScreenshot(0,getMainExecutor(),new TakeScreenshotCallback() {
            public void onFailure(int error) { if(valid(p)) reset("Capture error "+error); }
            public void onSuccess(ScreenshotResult result) {
                android.hardware.HardwareBuffer buffer=result.getHardwareBuffer();
                try {
                    if (!valid(p)) return;
                    if (!sameScreen()) { reset("Screen changed"); return; }
                    android.graphics.Bitmap raw=android.graphics.Bitmap.wrapHardwareBuffer(buffer,result.getColorSpace());
                    if (raw==null) { reset("No image"); return; }
                    width=raw.getWidth(); height=raw.getHeight();
                    new Thread(() -> {
                        try {
                            android.graphics.Bitmap image=raw.copy(android.graphics.Bitmap.Config.ARGB_8888,false);
                            raw.recycle();
                            double scale=Math.min(1,1280.0/Math.max(image.getWidth(),image.getHeight()));
                            android.graphics.Bitmap small=android.graphics.Bitmap.createScaledBitmap(image,(int)(image.getWidth()*scale),(int)(image.getHeight()*scale),true);
                            java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
                            small.compress(android.graphics.Bitmap.CompressFormat.JPEG,80,bytes);
                            small.recycle(); image.recycle();
                            if (Planner.active!=p) return;
                            String answer=p.next(bytes.toByteArray(),goal,previous);
                            handler.post(() -> { if(valid(p)) proposal(answer); });
                        } catch (Exception e) { handler.post(() -> { if(valid(p)) reset("Provider error"); }); }
                    }).start();
                } finally { buffer.close(); }
            }
        });
    }

    private int coordinate(String command,int axis) {
        return Math.round(Integer.parseInt(command.split(" ")[axis])*(axis==1 ? width-1 : height-1)/1000f);
    }

    private void proposal(String answer) {
        if (!sameScreen()) { reset("Screen changed"); return; }
        if (answer.matches("done|stop|HTTP [0-9]{3}")) { reset(answer); return; }
        if (answer.matches("scroll (up|down)")) { advance(answer); return; }
        if (answer.matches("tap [0-9]{1,3} [0-9]{1,3}")) {
            marker=new View(this);
            marker.setBackgroundColor(0xaaff2345);
            WindowManager.LayoutParams lp=new WindowManager.LayoutParams(40,40,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
            lp.gravity=Gravity.TOP | Gravity.LEFT;
            lp.x=coordinate(answer,1)-20; lp.y=coordinate(answer,2)-20;
            wm.addView(marker,lp);
        } else if (!answer.equals("back")) { reset("Invalid plan"); return; }
        pending=answer;
        run.setText(answer.equals("back") ? "Approve Back" : "Tap red point?");
        run.setEnabled(true);
    }

    private void clearMarker() {
        if (marker!=null) { wm.removeView(marker); marker=null; }
    }

    private void advance(String command) {
        Planner p=session;
        if (!valid(p) || !sameScreen()) { reset("Stopped"); return; }
        clearMarker();
        pending=null;
        run.setEnabled(false);
        run.setText("Checking…");
        history+=command+"; "; steps++;
        if (command.startsWith("tap ")) {
            android.graphics.Path path=new android.graphics.Path();
            path.moveTo(coordinate(command,1),coordinate(command,2));
            android.accessibilityservice.GestureDescription gesture=new android.accessibilityservice.GestureDescription.Builder()
                .addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(path,0,80)).build();
            if (!dispatchGesture(gesture,null,null)) { reset("Tap failed"); return; }
        } else if (!execute(command)) { reset("Action failed"); return; }
        handler.postDelayed(() -> { if(valid(p)) plan(); },1200);
    }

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
            if (pending == null) begin();
            else if (session!=null) advance(pending);
            else reset(execute(pending) ? "Done" : "No unique target or screen changed");
        });
        reset("Freefall");
        wm.addView(bar,lp);
        handler.post(refresh);
    }

    private void reset(String message) {
        clearMarker();
        if (session!=null && session==Planner.active) Planner.active=null;
        session=null;
        task=null; history=null;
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
        if (session!=null && android.os.Build.VERSION.SDK_INT>=30) { task=cmd; plan(); return; }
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
        handler.removeCallbacksAndMessages(null);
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
