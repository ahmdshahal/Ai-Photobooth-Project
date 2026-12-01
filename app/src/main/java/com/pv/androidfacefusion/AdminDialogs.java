package com.pv.androidfacefusion;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.widget.SwitchCompat;

import com.google.android.material.button.MaterialButton;

/**
 * Admin password prompt + admin settings dialog.
 *
 * The dialog saves persisted settings itself (AdminSettings / PrintManager) and tells the host
 * what to do about them through {@link Listener}. The host owns the runtime state.
 */
public final class AdminDialogs {

    // TODO: move to a configurable value (BuildConfig / AdminSettings) before shipping to events.
    private static final String ADMIN_PASSWORD = "0000";

    private AdminDialogs() {}

    /** Snapshot of the host's current state, used to initialise the dialog. */
    public static class State {
        public final boolean faceSwap;
        public final boolean online;
        public final boolean frontCamera;
        public final boolean colorFilterPanel;
        public final boolean layoutPanel;

        public State(boolean faceSwap, boolean online, boolean frontCamera,
                     boolean colorFilterPanel, boolean layoutPanel) {
            this.faceSwap = faceSwap;
            this.online = online;
            this.frontCamera = frontCamera;
            this.colorFilterPanel = colorFilterPanel;
            this.layoutPanel = layoutPanel;
        }
    }

    public interface Listener {
        /** Face swap switched on/off. The host should reset its session. */
        void onFaceSwapModeChanged(boolean enabled);

        void onOnlineModeChanged(boolean online);

        void onCameraChanged(boolean front);

        void onColorFilterPanelToggled(boolean visible);

        void onLayoutPanelToggled(boolean visible);

        /** The dialog was closed with "Done". */
        void onDone();
    }

    // ------------------------------------------------------------------ password

    public static void showPasswordDialog(Activity activity, AdminSettings settings, PrintManager printManager,
                                          State state, Listener listener) {
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Admin Configuration Settings");
        builder.setMessage("Input password admin:");

        final EditText input = new EditText(activity);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint("Password");

        // Margin for EditText in the Dialog
        FrameLayout container = new FrameLayout(activity);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = 60;
        params.rightMargin = 60;
        input.setLayoutParams(params);
        container.addView(input);
        builder.setView(container);

        builder.setPositiveButton("Enter", (dialog, which) -> {
            String enteredPassword = input.getText().toString().trim();
            if (ADMIN_PASSWORD.equals(enteredPassword)) {
                showSettingsDialog(activity, settings, printManager, state, listener);
            } else {
                Toast.makeText(activity, "Password wrong!", Toast.LENGTH_SHORT).show();
            }
        });

        builder.setNegativeButton("Cancel", (dialog, which) -> dialog.dismiss());
        builder.show();
    }

    // ------------------------------------------------------------------ settings

    private static void showSettingsDialog(Activity activity, AdminSettings settings, PrintManager printManager,
                                           State state, Listener listener) {
        View dialogView = activity.getLayoutInflater().inflate(R.layout.dialog_admin_settings, null);

        SwitchCompat switchFaceSwapMode = dialogView.findViewById(R.id.switchFaceSwapMode);
        SwitchCompat switchOnlineAdmin = dialogView.findViewById(R.id.switchOnlineAdmin);
        SwitchCompat switchCamera = dialogView.findViewById(R.id.switchCamera);
        SwitchCompat switchColorFilter = dialogView.findViewById(R.id.switchColorFilter);
        SwitchCompat switchLayoutSelector = dialogView.findViewById(R.id.switchLayoutSelector);

        // ---- Face swap / camera / panels

        // Local copy: the online switch only makes sense while face swap is on
        final boolean[] faceSwapOn = {state.faceSwap};

        switchOnlineAdmin.setVisibility(state.faceSwap ? View.VISIBLE : View.GONE);

        switchFaceSwapMode.setChecked(state.faceSwap);
        switchOnlineAdmin.setChecked(state.online);
        switchCamera.setChecked(state.frontCamera);
        switchColorFilter.setChecked(state.colorFilterPanel);
        switchLayoutSelector.setChecked(state.layoutPanel);

        switchFaceSwapMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            faceSwapOn[0] = isChecked;
            settings.setFaceSwapMode(isChecked);
            if (!isChecked) {
                settings.setOnlineMode(false);
                switchOnlineAdmin.setChecked(false);
            }

            switchOnlineAdmin.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            listener.onFaceSwapModeChanged(isChecked);

            Toast.makeText(activity, "Face Swap is: " + (isChecked ? "ACTIVE" : "INACTIVE"), Toast.LENGTH_SHORT).show();
        });

        switchOnlineAdmin.setOnCheckedChangeListener((buttonView, isChecked) -> {
            // Ignore the programmatic uncheck done above when face swap is turned off
            if (!faceSwapOn[0]) return;

            settings.setOnlineMode(isChecked);
            listener.onOnlineModeChanged(isChecked);

            Toast.makeText(activity, "Swap Mode Changed to: " + (isChecked ? "ONLINE" : "OFFLINE"), Toast.LENGTH_SHORT).show();
        });

        switchCamera.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.setFrontCamera(isChecked);
            listener.onCameraChanged(isChecked);

            Toast.makeText(activity, "Camera Changed to: " + (isChecked ? "FRONT" : "BACK"), Toast.LENGTH_SHORT).show();
        });

        switchColorFilter.setOnCheckedChangeListener((buttonView, isChecked) -> {
            listener.onColorFilterPanelToggled(isChecked);

            Toast.makeText(activity, isChecked
                    ? "Color Filter settings displayed, don't forget to hide it"
                    : "Color Filter settings hidden", Toast.LENGTH_SHORT).show();
        });

        switchLayoutSelector.setOnCheckedChangeListener((buttonView, isChecked) -> {
            listener.onLayoutPanelToggled(isChecked);

            Toast.makeText(activity, isChecked
                    ? "Layout settings displayed, don't forget to hide it"
                    : "Layout settings hidden", Toast.LENGTH_SHORT).show();
        });

        // ---- Printer

        RadioGroup radioPrintMethod = dialogView.findViewById(R.id.radioPrintMethod);
        EditText editBridgeUrl = dialogView.findViewById(R.id.editBridgeUrl);
        MaterialButton btnTestPrinter = dialogView.findViewById(R.id.btnTestPrinter);
        TextView txtPrintStatus = dialogView.findViewById(R.id.txtPrintStatus);

        boolean useBridge = printManager.getMethod() == PrintManager.Method.PC_BRIDGE;
        radioPrintMethod.check(useBridge ? R.id.radioPrintBridge : R.id.radioPrintNative);
        editBridgeUrl.setText(printManager.getBridgeUrl());
        editBridgeUrl.setEnabled(useBridge);
        btnTestPrinter.setEnabled(useBridge);

        radioPrintMethod.setOnCheckedChangeListener((group, checkedId) -> {
            boolean bridge = checkedId == R.id.radioPrintBridge;
            printManager.setMethod(bridge ? PrintManager.Method.PC_BRIDGE : PrintManager.Method.NATIVE_ANDROID);
            editBridgeUrl.setEnabled(bridge);
            btnTestPrinter.setEnabled(bridge);
        });

        btnTestPrinter.setOnClickListener(v -> {
            String url = PrintManager.normalizeUrl(editBridgeUrl.getText().toString());
            editBridgeUrl.setText(url);
            printManager.setBridgeUrl(url);
            txtPrintStatus.setText("Testing " + url + " ...");
            printManager.testConnection(url, new PrintManager.Callback() {
                @Override
                public void onSuccess() {
                    txtPrintStatus.setText("Bridge reachable");
                }

                @Override
                public void onError(String message) {
                    txtPrintStatus.setText(message);
                }
            });
        });

        new AlertDialog.Builder(activity)
                .setView(dialogView)
                .setPositiveButton("Done", (dialog, which) -> {
                    listener.onDone();
                    dialog.dismiss();
                })
                // Also covers tapping outside the dialog: the bridge URL is saved either way
                .setOnDismissListener(d -> printManager.setBridgeUrl(editBridgeUrl.getText().toString()))
                .show();
    }
}