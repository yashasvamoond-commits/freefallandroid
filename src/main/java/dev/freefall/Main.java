package dev.freefall;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;

public class Main extends Activity {
    private TextView status;
    public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(24 * getResources().getDisplayMetrics().density);
        panel.setPadding(pad, pad*2, pad, pad);
        ScrollView page = new ScrollView(this);
        page.addView(panel);
        setContentView(page);
        TextView title = new TextView(this);
        title.setText("Freefall");
        title.setTextSize(38);
        title.setTextColor(0xff3543ac);
        panel.addView(title);
        status = new TextView(this);
        status.setPadding(0,pad,0,pad);
        status.setTextSize(17);
        panel.addView(status);
        Button mic = new Button(this);
        mic.setText("Allow microphone");
        mic.setOnClickListener(v -> requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 1));
        panel.addView(mic);
        Button service = new Button(this);
        service.setText("Manage accessibility → Freefall");
        service.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        panel.addView(service);
    }
    protected void onResume() {
        super.onResume();
        status.setText(getString(R.string.disclosure) + "\n\nEnable Freefall in Accessibility. In another app, tap the floating button and say:\n\nTap Search\nScroll down / Scroll up\nBack / Home / Recents\n\nReview the suggested action before tapping Run. Long press the floating button to move it to the opposite edge. Disable the service to remove it.\n\nMicrophone: " + (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==0 ? "allowed" : "not granted"));
    }
}
