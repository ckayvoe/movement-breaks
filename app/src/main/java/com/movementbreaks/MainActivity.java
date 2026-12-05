package com.movementbreaks;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.NumberPicker;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final int REQ_NOTIFICATIONS = 42;

    private Switch enabledSwitch;
    private NumberPicker startPicker;
    private NumberPicker endPicker;
    private TextView statusText;
    private TextView warningText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Notifier.ensureChannel(this);

        enabledSwitch = findViewById(R.id.switch_enabled);
        startPicker = findViewById(R.id.picker_start);
        endPicker = findViewById(R.id.picker_end);
        statusText = findViewById(R.id.text_status);
        warningText = findViewById(R.id.text_warning);

        startPicker.setMinValue(0);
        startPicker.setMaxValue(23);
        endPicker.setMinValue(0);
        endPicker.setMaxValue(23);
        NumberPicker.Formatter twoDigits = value -> String.format("%02d:00", value);
        startPicker.setFormatter(twoDigits);
        endPicker.setFormatter(twoDigits);

        startPicker.setValue(Prefs.startHour(this));
        endPicker.setValue(Prefs.endHour(this));
        enabledSwitch.setChecked(Prefs.isEnabled(this));

        enabledSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                Prefs.setEnabled(MainActivity.this, isChecked);
                Scheduler.schedule(MainActivity.this);
                refresh();
            }
        });

        NumberPicker.OnValueChangeListener windowChanged = (picker, oldVal, newVal) -> {
            int start = startPicker.getValue();
            int end = endPicker.getValue();
            if (end < start) {
                end = start;
                endPicker.setValue(end);
                Toast.makeText(this, R.string.toast_window_fixed, Toast.LENGTH_SHORT).show();
            }
            Prefs.setWindow(this, start, end);
            Scheduler.schedule(this);
            refresh();
        };
        startPicker.setOnValueChangedListener(windowChanged);
        endPicker.setOnValueChangedListener(windowChanged);

        Button testButton = findViewById(R.id.button_test);
        testButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Notifier.showBreak(MainActivity.this);
            }
        });

        Button batteryButton = findViewById(R.id.button_battery);
        batteryButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestIgnoreBatteryOptimizations();
            }
        });

        Button exactButton = findViewById(R.id.button_exact);
        exactButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openExactAlarmSettings();
            }
        });

        requestNotificationPermissionIfNeeded();
        Scheduler.schedule(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        statusText.setText(Scheduler.describeNext(this));

        StringBuilder warnings = new StringBuilder();
        if (!notificationsAllowed()) {
            warnings.append(getString(R.string.warn_notifications)).append("\n\n");
        }
        if (!Scheduler.canScheduleExact(this)) {
            warnings.append(getString(R.string.warn_exact)).append("\n\n");
        }
        if (!ignoringBatteryOptimizations()) {
            warnings.append(getString(R.string.warn_battery)).append("\n\n");
        }
        warnings.append(getString(R.string.warn_samsung));

        warningText.setText(warnings.toString().trim());
    }

    private boolean notificationsAllowed() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true;
        }
        return checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsAllowed()) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refresh();
    }

    private boolean ignoringBatteryOptimizations() {
        PowerManager pm = getSystemService(PowerManager.class);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void requestIgnoreBatteryOptimizations() {
        if (ignoringBatteryOptimizations()) {
            Toast.makeText(this, R.string.toast_battery_already, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
        intent.setData(Uri.parse("package:" + getPackageName()));
        safeStart(intent, new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
    }

    private void openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
            intent.setData(Uri.parse("package:" + getPackageName()));
            safeStart(intent, appDetailsIntent());
        } else {
            safeStart(appDetailsIntent(), null);
        }
    }

    private Intent appDetailsIntent() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + getPackageName()));
        return intent;
    }

    private void safeStart(Intent primary, Intent fallback) {
        try {
            startActivity(primary);
        } catch (Exception first) {
            if (fallback == null) {
                Toast.makeText(this, R.string.toast_no_settings, Toast.LENGTH_LONG).show();
                return;
            }
            try {
                startActivity(fallback);
            } catch (Exception second) {
                Toast.makeText(this, R.string.toast_no_settings, Toast.LENGTH_LONG).show();
            }
        }
    }
}
