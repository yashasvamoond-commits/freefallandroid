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
        if (android.os.Build.VERSION.SDK_INT < 30) return;
        TextView info = new TextView(this);
        info.setText("\nAI vision • Android 11+\nEnable for one task. Open your target app, then press Start AI. Full screenshots (including notifications) and the task go to the chosen provider, possibly incurring charges. Scrolling is automatic; taps and Back require approval. Up to 8 actions. Keys stay in memory.\n");
        panel.addView(info);
        Spinner provider = new Spinner(this);
        provider.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{"Gemini", "OpenAI"}));
        panel.addView(provider);
        EditText model = field(panel,"Model (optional override)");
        EditText key = field(panel,"Provider API key");
        key.setInputType(129);
        EditText goal = field(panel,"Task (blank for voice)");
        Button arm = new Button(this);
        arm.setText("Allow screenshots for one AI task");
        arm.setOnClickListener(v -> {
            String name = provider.getSelectedItem().toString();
            String id = model.getText().toString().trim();
            if (id.isEmpty()) id = name.equals("Gemini") ? "gemini-2.5-flash" : "gpt-4o-mini";
            String token = key.getText().toString().trim();
            if (token.isEmpty()) { key.setError("API key required"); return; }
            Planner.active = new Planner(name,id,token,goal.getText().toString().trim());
            key.setText("");
            Toast.makeText(this,"Open target app and press Start AI",Toast.LENGTH_LONG).show();
        });
        panel.addView(arm);
        Button off = new Button(this);
        off.setText("Disable AI");
        off.setOnClickListener(v -> Planner.active = null);
        panel.addView(off);
    }
    private EditText field(LinearLayout panel,String hint) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setSaveEnabled(false);
        panel.addView(field);
        return field;
    }
    protected void onResume() {
        super.onResume();
        status.setText(getString(R.string.disclosure) + "\n\nEnable Freefall in Accessibility. In another app, tap the floating button and say:\n\nTap Search\nScroll down / Scroll up\nBack / Home / Recents\n\nReview the suggested action before tapping Run. Long press the floating button to move it to the opposite edge. Disable the service to remove it.\n\nMicrophone: " + (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==0 ? "allowed" : "not granted"));
    }
}
