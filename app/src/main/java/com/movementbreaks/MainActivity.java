package com.movementbreaks;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.RingtoneManager;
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
    private static final int REQ_RINGTONE = 77;

    private Switch enabledSwitch;
    private Switch vibrateSwitch;
    private Switch alarmVolumeSwitch;
    private NumberPicker startPicker;
    private NumberPicker endPicker;
    private TextView statusText;
    private TextView soundText;
    private TextView warningText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Notifier.ensureChannel(this);

        enabledSwitch = findViewById(R.id.switch_enabled);
        vibrateSwitch = findViewById(R.id.switch_vibrate);
        alarmVolumeSwitch = findViewById(R.id.switch_alarm_volume);
        startPicker = findViewById(R.id.picker_start);
        endPicker = findViewById(R.id.picker_end);
        statusText = findViewById(R.id.text_status);
        soundText = findViewById(R.id.text_sound);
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
        vibrateSwitch.setChecked(Prefs.vibrate(this));
        alarmVolumeSwitch.setChecked(Prefs.useAlarmStream(this));

        enabledSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                Prefs.setEnabled(MainActivity.this, isChecked);
                Scheduler.schedule(MainActivity.this);
                refresh();
            }
        });

        // Sound and vibration are baked into the channel at creation time, so any
        // change here has to rebuild it or the phone keeps the old alert.
        vibrateSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                Prefs.setVibrate(MainActivity.this, isChecked);
                Notifier.rebuildChannel(MainActivity.this);
                refresh();
            }
        });

        alarmVolumeSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                Prefs.setUseAlarmStream(MainActivity.this, isChecked);
                Notifier.rebuildChannel(MainActivity.this);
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

        findViewById(R.id.button_sound).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickRingtone();
            }
        });

        findViewById(R.id.button_test).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Notifier.showBreak(MainActivity.this);
            }
        });

        findViewById(R.id.button_battery).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestIgnoreBatteryOptimizations();
            }
        });

        findViewById(R.id.button_exact).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openExactAlarmSettings();
            }
        });

        findViewById(R.id.button_channel_settings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openChannelSettings();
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

    // ---- sound ----------------------------------------------------------

    private void pickRingtone() {
        Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
        // TYPE_ALL offers ringtones, notification tones and alarm tones together.
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, getString(R.string.sound_picker_title));
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                Prefs.isSilent(this) ? null : Prefs.soundUri(this));
        try {
            startActivityForResult(intent, REQ_RINGTONE);
        } catch (Exception e) {
            Toast.makeText(this, R.string.toast_no_picker, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_RINGTONE || resultCode != RESULT_OK) {
            return;
        }
        // Null picked-uri means the user chose "Silent".
        Uri picked = data == null
                ? null
                : data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
        Prefs.setSoundUri(this, picked);
        Notifier.rebuildChannel(this);
        refresh();
        Toast.makeText(this, getString(R.string.toast_sound_set, Notifier.currentSoundLabel(this)),
                Toast.LENGTH_SHORT).show();
    }

    // ---- status ---------------------------------------------------------

    private void refresh() {
        statusText.setText(Scheduler.describeNext(this));
        soundText.setText(getString(R.string.sound_current, Notifier.currentSoundLabel(this)));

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
        if (Prefs.useAlarmStream(this)) {
            warnings.append(getString(R.string.warn_alarm_volume)).append("\n\n");
        }
        warnings.append(getString(R.string.warn_channel_override)).append("\n\n");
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

    // ---- settings shortcuts ---------------------------------------------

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

    private void openChannelSettings() {
        Intent channel = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
        channel.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        channel.putExtra(Settings.EXTRA_CHANNEL_ID, Notifier.channelId(this));

        Intent appNotifications = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        appNotifications.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());

        safeStart(channel, appNotifications);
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
