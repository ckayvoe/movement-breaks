package com.movementbreaks;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.RangeSlider;

import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_NOTIFICATIONS = 42;
    private static final int REQ_RINGTONE = 77;

    private MaterialSwitch enabledSwitch;
    private MaterialSwitch vibrateSwitch;
    private MaterialSwitch alarmVolumeSwitch;
    private RangeSlider hoursSlider;
    private TextView statusText;
    private TextView windowText;
    private TextView windowCountText;
    private TextView soundText;
    private TextView setupOkText;
    private View rowNotifications;
    private View rowExact;
    private View rowBattery;
    private View rowDnd;
    private com.google.android.material.button.MaterialButton testButton;

    /** Set while code updates a control, so listeners do not treat it as user input. */
    private boolean binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Material You: adopts the phone's wallpaper palette where supported.
        DynamicColors.applyToActivityIfAvailable(this);
        setContentView(R.layout.activity_main);

        Notifier.ensureChannel(this);

        enabledSwitch = findViewById(R.id.switch_enabled);
        vibrateSwitch = findViewById(R.id.switch_vibrate);
        alarmVolumeSwitch = findViewById(R.id.switch_alarm_volume);
        hoursSlider = findViewById(R.id.slider_hours);
        statusText = findViewById(R.id.text_status);
        windowText = findViewById(R.id.text_window);
        windowCountText = findViewById(R.id.text_window_count);
        soundText = findViewById(R.id.text_sound);
        setupOkText = findViewById(R.id.text_setup_ok);
        rowNotifications = findViewById(R.id.row_notifications);
        rowExact = findViewById(R.id.row_exact);
        rowBattery = findViewById(R.id.row_battery);
        rowDnd = findViewById(R.id.row_dnd);
        testButton = findViewById(R.id.button_test);

        hoursSlider.setLabelFormatter(value -> hourLabel((int) value));
        hoursSlider.addOnChangeListener((slider, value, fromUser) -> {
            if (binding) {
                return;
            }
            List<Float> values = slider.getValues();
            if (values.size() < 2) {
                return;
            }
            int start = Math.round(values.get(0));
            int end = Math.round(values.get(1));
            Prefs.setWindow(this, start, end);
            Scheduler.schedule(this);
            refresh();
        });

        enabledSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (binding) {
                return;
            }
            Prefs.setEnabled(this, checked);
            Scheduler.schedule(this);
            refresh();
        });

        // Sound and vibration are fixed at channel creation, so each change
        // rebuilds the channel or the phone keeps playing the old alert.
        vibrateSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (binding) {
                return;
            }
            Prefs.setVibrate(this, checked);
            refresh();
        });

        alarmVolumeSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (binding) {
                return;
            }
            Prefs.setOverrideSilent(this, checked);
            refresh();
        });

        findViewById(R.id.row_ringtone).setOnClickListener(v -> pickRingtone());
        testButton.setOnClickListener(v -> toggleTest());
        findViewById(R.id.button_channel_settings).setOnClickListener(v -> openChannelSettings());

        ((MaterialButton) findViewById(R.id.button_fix_notifications))
                .setOnClickListener(v -> requestNotificationPermissionIfNeeded());
        ((MaterialButton) findViewById(R.id.button_fix_exact))
                .setOnClickListener(v -> openExactAlarmSettings());
        ((MaterialButton) findViewById(R.id.button_fix_battery))
                .setOnClickListener(v -> requestIgnoreBatteryOptimizations());
        ((MaterialButton) findViewById(R.id.button_fix_dnd))
                .setOnClickListener(v -> openDndAccessSettings());

        requestNotificationPermissionIfNeeded();
        Scheduler.schedule(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Picks up Do Not Disturb access granted while we were away.
        Notifier.ensureChannel(this);
        refresh();
    }

    private static String hourLabel(int hour) {
        return String.format(Locale.getDefault(), "%02d:00", hour);
    }

    private void refresh() {
        binding = true;
        try {
            int start = Prefs.startHour(this);
            int end = Prefs.endHour(this);

            enabledSwitch.setChecked(Prefs.isEnabled(this));
            vibrateSwitch.setChecked(Prefs.vibrate(this));
            alarmVolumeSwitch.setChecked(Prefs.overrideSilent(this));
            hoursSlider.setValues((float) start, (float) end);

            statusText.setText(Scheduler.describeNext(this));
            windowText.setText(getString(R.string.hours_range, hourLabel(start), hourLabel(end)));
            windowCountText.setText(getString(R.string.hours_count, end - start + 1));
            soundText.setText(Notifier.currentSoundLabel(this));

            boolean notificationsBad = !notificationsAllowed();
            boolean exactBad = !Scheduler.canScheduleExact(this);
            boolean batteryBad = !ignoringBatteryOptimizations();
            boolean dndBad = !Notifier.hasDndAccess(this);

            rowNotifications.setVisibility(notificationsBad ? View.VISIBLE : View.GONE);
            rowExact.setVisibility(exactBad ? View.VISIBLE : View.GONE);
            rowBattery.setVisibility(batteryBad ? View.VISIBLE : View.GONE);
            rowDnd.setVisibility(dndBad ? View.VISIBLE : View.GONE);
            setupOkText.setVisibility(
                    (notificationsBad || exactBad || batteryBad || dndBad) ? View.GONE : View.VISIBLE);

            testButton.setText(AlertService.isRunning()
                    ? R.string.button_test_stop : R.string.button_test);
        } finally {
            binding = false;
        }
    }

    // ---- sound ----------------------------------------------------------

    private void pickRingtone() {
        Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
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
        Uri picked = data == null
                ? null
                : data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
        Prefs.setSoundUri(this, picked);
        refresh();
        Toast.makeText(this, getString(R.string.toast_sound_set, Notifier.currentSoundLabel(this)),
                Toast.LENGTH_SHORT).show();
    }

    // ---- permissions -----------------------------------------------------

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

    private void openChannelSettings() {
        Intent channel = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
        channel.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        channel.putExtra(Settings.EXTRA_CHANNEL_ID, Notifier.channelId(this));

        Intent appNotifications = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        appNotifications.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());

        safeStart(channel, appNotifications);
    }

    /** Rings the real alert so the chosen tone, volume and vibration can be judged. */
    private void toggleTest() {
        if (AlertService.isRunning()) {
            AlertService.stopIfRunning();
            Notifier.cancel(this);
        } else {
            AlarmReceiver.startAlert(this);
        }
        // The service flips state asynchronously; re-read it shortly after.
        testButton.postDelayed(this::refresh, 400);
    }

    private void openDndAccessSettings() {
        safeStart(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),
                appDetailsIntent());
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
