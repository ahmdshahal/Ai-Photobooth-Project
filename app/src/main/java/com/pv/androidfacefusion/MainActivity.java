package com.pv.androidfacefusion;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.InputType;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.media3.common.MediaItem;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.arthenica.ffmpegkit.FFmpegKit;
import com.arthenica.ffmpegkit.ReturnCode;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.FutureTarget;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.common.util.concurrent.ListenableFuture;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity implements SavedFacesAdapter.OnFaceActionListener {

    private static final String TAG = "MainActivity";

    // RunPod API
    private static final String RUNPOD_API_KEY = BuildConfig.RUNPOD_API_KEY;
    private static final String RUNPOD_ENDPOINT_ID = BuildConfig.RUNPOD_ENDPOINT_ID;

    private Handler pollHandler = new Handler(Looper.getMainLooper());
    private Runnable pollRunnable;
    private int pollCount = 0;
    private final int MAX_POLL_ATTEMPTS = 150;

    private enum ImagePickerTarget {
        STANDARD_SOURCE,
        STANDARD_TARGET,
        ADD_SAVED_FACE,
        LIBRARY_TARGET
    }

    // Scroll View
    private NestedScrollView nestedScrollView;

    // Mode Switcher Views
    private MaterialButtonToggleGroup modeToggleGroup;
    private MaterialButton btnModeStandard, btnModeLibrary;
    private LinearLayout standardSwapContainer, librarySwapContainer;

    // Standard Swap Views
    private MaterialCardView cameraCard, templateCard;
    private ImageView sourceImageView, resultImageView;
    private PlayerView resultVideoView;
    private ExoPlayer resultPlayer;
    private FaceOverlayImageView targetImageView;
    private HorizontalScrollView targetFaceChipScrollView;
    private ChipGroup targetFaceChipGroup;
    private TextView targetFaceStatusText;
    private List<FaceDetector.Face> targetFacesList = new ArrayList<>();
    private MaterialButton btnTakeASelfie;
    private RecyclerView templateRecyclerView;
    private TemplateAdapter templateAdapter;
    private List<TemplateItem> templateList = new ArrayList<>();
    private MaterialButton btnSelectSourceLocal, btnSelectSourceUrl;
    private MaterialButton btnSelectTargetLocal, btnSelectTargetUrl;
    private MaterialButton btnProcess, btnReset;
    private MaterialButton btnBackToTemplates;

    // Library Views
    private MaterialButton btnAddSavedFace;
    private TextView emptyLibraryText;
    private RecyclerView savedFacesRecyclerView;
    private SavedFacesAdapter savedFacesAdapter;
    private FaceLibraryManager libraryManager;

    private FaceOverlayImageView libraryTargetImageView;
    private MaterialButton btnSelectLibraryTargetLocal, btnSelectLibraryTargetUrl;
    private TextView libraryTargetStatusText;
    private RecyclerView targetMappingRecyclerView;
    private TargetFaceMappingAdapter targetMappingAdapter;
    private MaterialButton btnLibraryProcess, btnLibraryReset;

    // Shared Result & Overlay Views
    private MaterialButton btnSaveResult, btnShareResult, btnPrintResult;
    private LinearProgressIndicator progressBar;
    private MaterialCardView resultCard;
    private FrameLayout downloadOverlay;
    private TextView overlayTitle, overlayStatus, overlayPercent;
    private LinearProgressIndicator overlayProgress;

    // Bitmaps
    private Bitmap sourceBitmap, targetBitmap, libraryTargetBitmap, resultBitmap, originResultBitmap;
    private List<FaceDetector.Face> libraryTargetFacesList = new ArrayList<>();

    // Models & Execution
    private FaceDetector faceDetector;
    private FaceEmbedder faceEmbedder;
    private FaceSwapper faceSwapper;
    private FaceFusionProcessor processor;
    private ExecutorService executorService;
    private PrintManager printManager;

    private ImagePickerTarget currentImageTarget = ImagePickerTarget.STANDARD_SOURCE;
    private ActivityResultLauncher<Intent> imagePickerLauncher;
    private ActivityResultLauncher<String[]> permissionLauncher;

    // Take Selfie
    private Uri sourceImageUri;
    private ActivityResultLauncher<Uri> takePictureLauncher;
    private PreviewView viewFinder;
    private ImageView templateSelectedImage;
    private TextView tvCountdown;
    private Button btnCapture;

    private ImageCapture imageCapture;
    private ExecutorService cameraExecutor;

    // Screen Saver Views & Timer
    private FrameLayout screenSaverContainer;
    private VideoView screenSaverVideo;
    private Handler inactivityHandler = new Handler(Looper.getMainLooper());
    private Runnable inactivityRunnable;
    private final long INACTIVITY_TIMEOUT = 90000; // 90 sec

    // Animation Swap Face Video
    private FrameLayout animVideoContainer;
    private PlayerView animVideoView;
    private ExoPlayer player;

    // Chip Category
    private ChipGroup categoryChipGroup;

    // Admin Settings & Invisible Button
    private View btnAdminSecret;
    private int adminClickCount = 0;
    private long lastClickTime = 0;
    private static final int REQUIRED_ADMIN_CLICKS = 5;
    private static final long MAX_CLICK_INTERVAL_MS = 2000;
    private static final String ADMIN_PASSWORD = "0000";

    // SharedPreferences to save switch online mode status
    private static final String PREFS_NAME = "AdminPrefs";

    // Camera mode
    private static final String KEY_CAMERA_MODE = "is_front_camera";
    private boolean isFrontCamera = false;

    // Face Swap Mode
    private static final String KEY_FACESWAP_MODE = "is_faceswap_mode";
    private boolean isFaceSwapMode = true;
    private static final String KEY_ONLINE_MODE = "is_online_mode";
    private boolean isOnlineMode = false;

    // Color Filter
    private static final String KEY_FILTER = "selected_filter";
    private static final String KEY_OVERLAY = "selected_overlay";
    private boolean isConfigureColorFilter = false;
    private LinearLayout colorFilterLayout;
    private ChipGroup cameraFilterChipGroup;
    public enum FilterType {
        NORMAL,
        GRAYSCALE,
        SEPIA,
        INVERT,
        WARM,
        BLACK_AND_WHITE,
        VINTAGE,
        COOL,
        VIVID
    }
    private FilterType currentFilter = FilterType.NORMAL;
    private int currentFrameResource = 0;

    // Layout
    private static final String KEY_LAYOUT = "selected_layout";
    private boolean isConfigureLayout;
    public enum LayoutType {
        NONE (1),
        NEWSPAPER (1),
        MAGAZINE (1),
        LAYOUT_A (3),
        LAYOUT_B (3),
        LAYOUT_C (3),
        LAYOUT_D (4),
        LAYOUT_E (4),
        LAYOUT_F (2),
        LAYOUT_G (2);/*,
        LAYOUT_H (2),
        LAYOUT_I (1),
        LAYOUT_J (4),
        LAYOUT_K (3),
        LAYOUT_L (3),
        LAYOUT_M (2),
        LAYOUT_N (4),
        LAYOUT_O (2);*/
        private final int requiredPhotos;

        LayoutType(int requiredPhotos) {
            this.requiredPhotos = requiredPhotos;
        }

        public int getRequiredPhotos() {
            return requiredPhotos;
        }
    }
    private LayoutType currentLayout = LayoutType.NONE;
    private LinearLayout layoutSelectorLayout;
    private ChipGroup layoutSelectorChipGroup;
    private List<Bitmap> capturedPhotosList = new ArrayList<>();
    private int maxPhotosRequired = 1;
    private int currentReplaceIndex = -1;
    private LinearLayout capturedPhotosContainer;
    private TextView tvPhotoCounter;
    private List<Bitmap> targetTemplatesList = new ArrayList<>();
    private ImageView previewCapturedImageView;
    private View multiPhotoTrackerLayout;
    private View previewCard;
    private Bitmap currentPreviewBitmap;
    private List<Bitmap> swappedPhotosList = new ArrayList<>();

    // Drawing Mode
    private DrawingView drawingView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        animVideoView = findViewById(R.id.animVideoView);

        // Initialize EoPlayer
        player = new ExoPlayer.Builder(this).build();
        animVideoView.setPlayer(player);

        // Camera View
        cameraFilterChipGroup = findViewById(R.id.cameraFilterChipGroup);
        layoutSelectorChipGroup = findViewById(R.id.layoutSelectorChipGroup);
        viewFinder = findViewById(R.id.viewFinder);
        tvCountdown = findViewById(R.id.tvCountdown);
        btnCapture = findViewById(R.id.btnCapture);

        cameraExecutor = Executors.newSingleThreadExecutor();

        //startCamera();

        btnCapture.setOnClickListener(v -> startTimerAndCapture());

        // Set Video URI
        Uri videoUri = Uri.parse("android.resource://" + getPackageName() + "/" + R.raw.tunnel);
        MediaItem mediaItem = MediaItem.fromUri(videoUri);

        player.setMediaItem(mediaItem);
        player.setRepeatMode(ExoPlayer.REPEAT_MODE_ONE);
        player.prepare();

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        libraryManager = new FaceLibraryManager(this);

        loadAdminSettings();

        initViews();
        setupAdminSecretTrigger();
        setupCameraFilterChips();
        setupLayoutSelectorChips();
        initModels();
        setupListeners();
        requestPermissions();
        loadSavedFaces();
        setFaceSwapMode();
        updateThumbnailUI();
    }

    private void initViews() {
        // Scroll View
        nestedScrollView = findViewById(R.id.scrollView);
        nestedScrollView.setVisibility(View.GONE);

        // Admin Settings
        btnAdminSecret = findViewById(R.id.btnAdminSecret);

        // Mode Switcher
        modeToggleGroup = findViewById(R.id.modeToggleGroup);
        btnModeStandard = findViewById(R.id.btnModeStandard);
        btnModeLibrary = findViewById(R.id.btnModeLibrary);
        standardSwapContainer = findViewById(R.id.standardSwapContainer);
        librarySwapContainer = findViewById(R.id.librarySwapContainer);

        // Standard Swap Views
        cameraCard = findViewById(R.id.cameraCard);
        cameraCard.setVisibility(isFaceSwapMode ? View.GONE : View.VISIBLE);
        templateCard = findViewById(R.id.templateCard);
        sourceImageView = findViewById(R.id.sourceImageView);
        sourceImageView.setVisibility(View.GONE);
        targetImageView = findViewById(R.id.targetImageView);
        targetFaceChipScrollView = findViewById(R.id.targetFaceChipScrollView);
        targetFaceChipGroup = findViewById(R.id.targetFaceChipGroup);
        targetFaceStatusText = findViewById(R.id.targetFaceStatusText);
        btnTakeASelfie = findViewById((R.id.btnTakeASelfie));
        btnSelectSourceLocal = findViewById(R.id.btnSelectSourceLocal);
        btnSelectSourceUrl = findViewById(R.id.btnSelectSourceUrl);
        btnSelectTargetLocal = findViewById(R.id.btnSelectTargetLocal);
        btnSelectTargetUrl = findViewById(R.id.btnSelectTargetUrl);
        btnProcess = findViewById(R.id.btnProcess);
        btnProcess.setVisibility(View.GONE);
        btnReset = findViewById(R.id.btnReset);
        btnReset.setVisibility(View.GONE);
        btnBackToTemplates = findViewById(R.id.btnBackToTemplate);

        // Image Templates
        templateSelectedImage = findViewById(R.id.templateSelectedImage);
        templateRecyclerView = findViewById(R.id.templateRecyclerView);
        templateRecyclerView.setLayoutManager(new GridLayoutManager(this, 2));

        setupTemplateData();

        templateAdapter = new TemplateAdapter(templateList, item -> {
            onTemplateSelected(item.getDrawableResId());
            SelectedToast(this, item.getTitle());
        });
        templateRecyclerView.setAdapter(templateAdapter);

        // Library Views
        btnAddSavedFace = findViewById(R.id.btnAddSavedFace);
        emptyLibraryText = findViewById(R.id.emptyLibraryText);
        savedFacesRecyclerView = findViewById(R.id.savedFacesRecyclerView);
        savedFacesRecyclerView.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        savedFacesAdapter = new SavedFacesAdapter(this, libraryManager, this);
        savedFacesRecyclerView.setAdapter(savedFacesAdapter);

        libraryTargetImageView = findViewById(R.id.libraryTargetImageView);
        btnSelectLibraryTargetLocal = findViewById(R.id.btnSelectLibraryTargetLocal);
        btnSelectLibraryTargetUrl = findViewById(R.id.btnSelectLibraryTargetUrl);
        libraryTargetStatusText = findViewById(R.id.libraryTargetStatusText);
        targetMappingRecyclerView = findViewById(R.id.targetMappingRecyclerView);
        targetMappingRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        targetMappingAdapter = new TargetFaceMappingAdapter(this);
        targetMappingRecyclerView.setAdapter(targetMappingAdapter);
        btnLibraryProcess = findViewById(R.id.btnLibraryProcess);
        btnLibraryReset = findViewById(R.id.btnLibraryReset);

        // Shared Result & Overlay Views
        resultImageView = findViewById(R.id.resultImageView);
        resultVideoView = findViewById(R.id.resultVideoView);
        resultPlayer = new ExoPlayer.Builder(this).build();
        resultVideoView.setPlayer(resultPlayer);
        btnSaveResult = findViewById(R.id.btnSaveResult);
        btnShareResult = findViewById(R.id.btnShareResult);
        btnPrintResult = findViewById(R.id.btnPrintResult);
        progressBar = findViewById(R.id.progressBar);
        resultCard = findViewById(R.id.resultCard);
        resultCard.setVisibility(View.GONE);
        colorFilterLayout = findViewById(R.id.colorFilterLayout);
        colorFilterLayout.setVisibility(View.GONE);
        layoutSelectorLayout = findViewById(R.id.layoutSelectorLayout);
        layoutSelectorLayout.setVisibility(View.GONE);

        downloadOverlay = findViewById(R.id.downloadOverlay);
        overlayTitle = findViewById(R.id.overlayTitle);
        overlayStatus = findViewById(R.id.overlayStatus);
        overlayPercent = findViewById(R.id.overlayPercent);
        overlayProgress = findViewById(R.id.overlayProgress);

        executorService = Executors.newSingleThreadExecutor();
        printManager = new PrintManager(getApplicationContext());

        // Launchers
        imagePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Uri imageUri = result.getData().getData();
                        if (imageUri != null) {
                            loadImageFromUri(imageUri, currentImageTarget);
                        }
                    }
                }
        );

        permissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {
                    Boolean cameraGranted = result.getOrDefault(Manifest.permission.CAMERA, false);
                    Boolean storageGranted = result.getOrDefault(Manifest.permission.WRITE_EXTERNAL_STORAGE, false);

                    if (cameraGranted != null && cameraGranted){
                        //startCamera();
                    }

                    if (result.containsKey(Manifest.permission.WRITE_EXTERNAL_STORAGE) && (storageGranted == null || !storageGranted)) {
                        Toast.makeText(this, "Storage permission is required to save images", Toast.LENGTH_SHORT).show();
                    }
                }
        );

        takePictureLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicture(),
                isSuccess -> {
                    if (isSuccess && sourceImageUri != null){
                        Glide.with(this).load(sourceImageUri).into(sourceImageView);
                        loadImageFromUri(sourceImageUri, ImagePickerTarget.STANDARD_SOURCE);
                    }
                }
        );

        // Setup Screen Saver
        screenSaverContainer = findViewById(R.id.screenSaverContainer);
        screenSaverVideo = findViewById(R.id.screenSaverVideo);

        String videoPath = "android.resource://" + getPackageName() + "/" + R.raw.screensaver_video;
        screenSaverVideo.setVideoURI(Uri.parse(videoPath));
        screenSaverVideo.setOnPreparedListener(mp -> mp.setLooping(true));
        screenSaverVideo.start();

        // Setup Timer 60 sec
        inactivityRunnable = this::showScreenSaver;
        startInactivityTimer();

        // Setup Animation Swap Face Video
        animVideoContainer = findViewById(R.id.animVideoContainer);

        // Chip Category
        categoryChipGroup = findViewById(R.id.categoryChipGroup);
        categoryChipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (!checkedIds.isEmpty()) {
                int checkedId = checkedIds.get(0);
                if (checkedId == R.id.chipAll) {
                    filterTemplates("All");
                } else if (checkedId == R.id.chipArmor) {
                    filterTemplates("ARMOR");
                } else if (checkedId == R.id.chipCity) {
                    filterTemplates("CITY");
                } else if (checkedId == R.id.chipCommand) {
                    filterTemplates("COMMAND");
                }
            }
        });

        // Layout
        tvPhotoCounter = findViewById(R.id.tvPhotoCounter);
        capturedPhotosContainer = findViewById(R.id.capturedPhotosContainer);
        multiPhotoTrackerLayout = findViewById(R.id.multiPhotoTrackerLayout);
        previewCard = findViewById(R.id.previewCard);
        previewCapturedImageView = findViewById(R.id.previewCapturedImageView);

        previewCapturedImageView.setOnClickListener(v -> {
            if (currentPreviewBitmap != null) {
                openImagePreview(currentPreviewBitmap);
            }
        });

        // Drawing Mode
        drawingView = findViewById(R.id.drawingView);

        Button btnUndo = findViewById(R.id.btnUndo);
        Button btnRedo = findViewById(R.id.btnRedo);
        Button btnClear = findViewById(R.id.btnClear);

        Button btnColorBlack = findViewById(R.id.btnColorBlack);
        Button btnColorRed = findViewById(R.id.btnColorRed);
        Button btnSizeThin = findViewById(R.id.btnSizeThin);
        Button btnSizeThick = findViewById(R.id.btnSizeThick);

        // Control Undo / Redo / Clear
        btnUndo.setOnClickListener(v -> drawingView.undo());
        btnRedo.setOnClickListener(v -> drawingView.redo());
        btnClear.setOnClickListener(v -> drawingView.clearCanvas());

        // Change Brush Color
        btnColorBlack.setOnClickListener(v -> drawingView.setBrushColor(Color.BLACK));
        btnColorRed.setOnClickListener(v -> drawingView.setBrushColor(Color.RED));

        // Change Brush Size (Thickness)
        btnSizeThin.setOnClickListener(v -> drawingView.setBrushSize(8f));
        btnSizeThick.setOnClickListener(v -> drawingView.setBrushSize(30f));
    }

    private void setupAdminSecretTrigger() {
        if (btnAdminSecret != null) {
            btnAdminSecret.setOnClickListener(v -> {
                long currentTime = System.currentTimeMillis();

                if (currentTime - lastClickTime > MAX_CLICK_INTERVAL_MS) {
                    adminClickCount = 1;
                } else {
                    adminClickCount++;
                }
                lastClickTime = currentTime;

                if (adminClickCount >= REQUIRED_ADMIN_CLICKS) {
                    adminClickCount = 0;
                    showAdminPasswordDialog();
                }
            });
        }
    }

    private void showAdminPasswordDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Admin Configuration Settings");
        builder.setMessage("Input password admin:");

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint("Password");

        // Margin for EditText in the Dialog
        FrameLayout container = new FrameLayout(this);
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
                showAdminSettingsDialog();
            } else {
                Toast.makeText(this, "Password wrong!", Toast.LENGTH_SHORT).show();
            }
        });

        builder.setNegativeButton("Cancel", (dialog, which) -> dialog.dismiss());
        builder.show();
    }

    private void showAdminSettingsDialog() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_admin_settings, null);
        SwitchCompat switchFaceSwapMode = dialogView.findViewById(R.id.switchFaceSwapMode);
        SwitchCompat switchOnlineAdmin = dialogView.findViewById(R.id.switchOnlineAdmin);
        SwitchCompat switchCamera = dialogView.findViewById(R.id.switchCamera);
        SwitchCompat switchColorFilter = dialogView.findViewById(R.id.switchColorFilter);
        SwitchCompat switchLayoutSelector = dialogView.findViewById(R.id.switchLayoutSelector);

        // Printer settings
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

        switchOnlineAdmin.setVisibility(isFaceSwapMode ? View.VISIBLE : View.GONE);

        //Spinner spinnerFilter = dialogView.findViewById(R.id.spinnerFilter);
        Spinner spinnerOverlay = dialogView.findViewById(R.id.spinnerOverlay);

        // Sync status from variable
        switchFaceSwapMode.setChecked(isFaceSwapMode);
        switchOnlineAdmin.setChecked(isOnlineMode);
        switchCamera.setChecked(isFrontCamera);
        switchColorFilter.setChecked(isConfigureColorFilter);
        switchLayoutSelector.setChecked(isConfigureLayout);

        switchFaceSwapMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            isFaceSwapMode = isChecked;
            isOnlineMode = isFaceSwapMode && isOnlineMode;

            // Save status to SharedPreferences
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_FACESWAP_MODE, isChecked)
                    .apply();
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_ONLINE_MODE, isOnlineMode)
                    .apply();

            switchOnlineAdmin.setVisibility(isFaceSwapMode ? View.VISIBLE : View.GONE);

            setFaceSwapMode();

            Toast.makeText(this, "Face Swap is: " + (isChecked ? "ACTIVE" : "INACTIVE"), Toast.LENGTH_SHORT).show();
        });

        switchOnlineAdmin.setOnCheckedChangeListener((buttonView, isChecked) -> {
            isOnlineMode = isChecked;

            // Save status to SharedPreferences
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_ONLINE_MODE, isChecked)
                    .apply();

            Toast.makeText(this, "Swap Mode Changed to: " + (isChecked ? "ONLINE" : "OFFLINE"), Toast.LENGTH_SHORT).show();
        });

        switchCamera.setOnCheckedChangeListener((buttonView, isChecked) -> {
            isFrontCamera = isChecked;
            stopCamera();

            // Save status to Shared Preferences
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_CAMERA_MODE, isChecked)
                    .apply();

            startCamera();

            Toast.makeText(this, "Camera Changed to: " + (isChecked ? "FRONT" : "BACK"), Toast.LENGTH_SHORT).show();
        });

        switchColorFilter.setOnCheckedChangeListener((buttonView, isChecked) -> {
            isConfigureColorFilter = isChecked;

            colorFilterLayout.setVisibility(isConfigureColorFilter ? View.VISIBLE : View.GONE);

            Toast.makeText(this, (isChecked ? "Color Filter settings displayed, don't forget to hide it" : "Color Filter settings hidden"), Toast.LENGTH_SHORT).show();
        });

        switchLayoutSelector.setOnCheckedChangeListener((buttonView, isChecked) -> {
            isConfigureLayout = isChecked;

            layoutSelectorLayout.setVisibility(isConfigureLayout ? View.VISIBLE : View.GONE);

            Toast.makeText(this, (isChecked ? "Layout settings displayed, don't forget to hide it" : "Layout settings hidden"), Toast.LENGTH_SHORT).show();
        });

        String[] overlayNames = {"None", "Cyberpunk Frame", "Neon Border"};
        int[] overlayResources = {0, R.drawable.armor_1, R.drawable.city_1};

        ArrayAdapter<String> overlayAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, overlayNames);
        overlayAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerOverlay.setAdapter(overlayAdapter);

        int selectedOverlayIndex = 0;
        for (int i = 0; i < overlayResources.length; i++) {
            if (overlayResources[i] == currentFrameResource) {
                selectedOverlayIndex = i;
                break;
            }
        }
        spinnerOverlay.setSelection(selectedOverlayIndex);

        new AlertDialog.Builder(this)
                .setView(dialogView)
                .setPositiveButton("Done", (dialog, which) -> {
                    // Save Selected Filter and Overlay
                    //FilterType selectedFilter = FilterType.values()[spinnerFilter.getSelectedItemPosition()];
                    int selectedOverlay = overlayResources[spinnerOverlay.getSelectedItemPosition()];

                    //saveAdminSettings(selectedFilter, selectedOverlay);
                    if (originResultBitmap != null){
                        processCapturedPhoto();
                    }

                    dialog.dismiss();
                })
                .setOnDismissListener(d ->
                        printManager.setBridgeUrl(editBridgeUrl.getText().toString()))
                .show();
    }

    private void setFaceSwapMode(){
        if (sourceBitmap != null) { sourceBitmap.recycle(); sourceBitmap = null; }
        if (targetBitmap != null) { targetBitmap.recycle(); targetBitmap = null; }
        if (resultBitmap != null) { resultBitmap.recycle(); resultBitmap = null; }
        if (originResultBitmap != null) { originResultBitmap.recycle(); originResultBitmap = null; }

        sourceImageView.setImageDrawable(null);
        targetImageView.setImageDrawable(null);
        templateSelectedImage.setImageDrawable(null);
        resultImageView.setImageDrawable(null);
        targetImageView.setFaces(null);
        targetFacesList.clear();

        targetFaceChipGroup.removeAllViews();

        stopAnimationVideo();

        for (Bitmap b : capturedPhotosList) {
            if (b != null && !b.isRecycled()) b.recycle();
        }
        capturedPhotosList.clear();
        targetTemplatesList.clear();
        setPreviewImage(null);
        currentReplaceIndex = -1;

        for (Bitmap b : swappedPhotosList) {
            if (b != null && !b.isRecycled()) b.recycle();
        }
        swappedPhotosList.clear();

        runOnUiThread(() -> {
            templateCard.setVisibility(isFaceSwapMode ? View.VISIBLE : View.GONE);
            cameraCard.setVisibility(isFaceSwapMode ? View.GONE : View.VISIBLE);
            btnBackToTemplates.setVisibility(isFaceSwapMode ? View.VISIBLE : View.GONE);
            resultCard.setVisibility(View.GONE);
            templateSelectedImage.setVisibility(isFaceSwapMode ? View.VISIBLE : View.GONE);
            animVideoContainer.setVisibility(View.GONE);

            targetFaceStatusText.setVisibility(View.GONE);
            targetFaceChipScrollView.setVisibility(View.GONE);

            multiPhotoTrackerLayout.setVisibility(View.GONE);
            updateThumbnailUI();
        });

        if (!isFaceSwapMode){
            startCamera();
        }else {
            stopCamera();
        }

        if (resultPlayer != null) {
            resultPlayer.stop();
        }
        resultVideoView.setVisibility(View.GONE);
        resultImageView.setVisibility(View.VISIBLE);
    }

    private void saveAdminSettings(int selectedOverlayResource) {
        SharedPreferences preferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        SharedPreferences.Editor editor = preferences.edit();

        // Save filter settings
        //editor.putString(KEY_FILTER, selectedFilter.name());

        // Save overlay settings
        editor.putInt(KEY_OVERLAY, selectedOverlayResource);

        editor.apply();

        //currentFilter = selectedFilter;
        currentFrameResource = selectedOverlayResource;
    }

    private void loadAdminSettings() {
        SharedPreferences preferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        isFaceSwapMode = preferences.getBoolean(KEY_FACESWAP_MODE, true);
        isOnlineMode = preferences.getBoolean(KEY_ONLINE_MODE, false);
        isFrontCamera = preferences.getBoolean(KEY_CAMERA_MODE, false);

        String filterName = preferences.getString(KEY_FILTER, FilterType.NORMAL.name());
        currentFilter = FilterType.valueOf(filterName);

        String layoutName = preferences.getString(KEY_LAYOUT, LayoutType.NONE.name());
        currentLayout = LayoutType.valueOf(layoutName);
        maxPhotosRequired = currentLayout.getRequiredPhotos();

        currentFrameResource = preferences.getInt(KEY_OVERLAY, 0);
    }

    private void filterTemplates(String category) {
        List<TemplateItem> filteredList = new ArrayList<>();
        boolean showCategoryText;

        if (category.equals("All")) {
            filteredList.addAll(templateList);
            showCategoryText = true;
        } else {
            for (TemplateItem item : templateList) {
                if (item.getCategory().equalsIgnoreCase(category)) {
                    filteredList.add(item);
                }
            }
            showCategoryText = false;
        }

        templateAdapter.updateData(filteredList, showCategoryText);
    }

    private void setupTemplateData() {
        // ARMOR
        templateList.add(new TemplateItem(R.drawable.armor_1, "ARMOR", "Blue Hud Hijab Agent 2"));
        templateList.add(new TemplateItem(R.drawable.armor_2, "ARMOR", "Blue Hud Operative 2"));
        templateList.add(new TemplateItem(R.drawable.armor_3, "ARMOR", "Blue Visor Soldier 2"));
        templateList.add(new TemplateItem(R.drawable.armor_4, "ARMOR", "Halo Corridor Sentinel 2"));
        templateList.add(new TemplateItem(R.drawable.armor_5, "ARMOR", "Jawplate Operative 2"));
        templateList.add(new TemplateItem(R.drawable.armor_6, "ARMOR", "Orange Headset Ranger 2"));
        templateList.add(new TemplateItem(R.drawable.armor_7, "ARMOR", "White Hair Commando 2"));
        templateList.add(new TemplateItem(R.drawable.armor_8, "ARMOR", "Yellow Hazard Ranger 2"));

        // CITY
        templateList.add(new TemplateItem(R.drawable.city_1, "CITY", "Black Veil Gatewalker 2"));
        templateList.add(new TemplateItem(R.drawable.city_2, "CITY", "Cream Cargo Thinker 2"));
        templateList.add(new TemplateItem(R.drawable.city_3, "CITY", "Cyan Jacket Lookback 2"));
        templateList.add(new TemplateItem(R.drawable.city_4, "CITY", "Dawn Hijab Scout 2"));
        templateList.add(new TemplateItem(R.drawable.city_5, "CITY", "Green Visor Crouch 2"));
        templateList.add(new TemplateItem(R.drawable.city_6, "CITY", "Neon Green Racer 2"));
        templateList.add(new TemplateItem(R.drawable.city_7, "CITY", "Neon Plaza Walker 2"));
        templateList.add(new TemplateItem(R.drawable.city_8, "CITY", "Neon Trench Agent 2"));
        templateList.add(new TemplateItem(R.drawable.city_9, "CITY", "Orange Google Operative 2"));
        templateList.add(new TemplateItem(R.drawable.city_10, "CITY", "Pearl Steps Dreamer 2"));
        templateList.add(new TemplateItem(R.drawable.city_11, "CITY", "Pink Strap Operative 2"));
        templateList.add(new TemplateItem(R.drawable.city_12, "CITY", "Silver Hijab Walker 2"));
        templateList.add(new TemplateItem(R.drawable.city_13, "CITY", "Silver Suit Lookback 2"));
        templateList.add(new TemplateItem(R.drawable.city_14, "CITY", "Solarpunk Hijab Guardian 2"));
        templateList.add(new TemplateItem(R.drawable.city_15, "CITY", "White Braid Armor Pilot 2"));
        templateList.add(new TemplateItem(R.drawable.city_16, "CITY", "White Cape Envoy 2"));

        // COMMAND
        templateList.add(new TemplateItem(R.drawable.command_1, "COMMAND", "Chrome Visor Analyst 2"));
        templateList.add(new TemplateItem(R.drawable.command_2, "COMMAND", "Holo Hijab Officer 2"));
        templateList.add(new TemplateItem(R.drawable.command_3, "COMMAND", "Holo Reach Operator 2"));
        templateList.add(new TemplateItem(R.drawable.command_4, "COMMAND", "Iridescent Console Pilot 2"));
        templateList.add(new TemplateItem(R.drawable.command_5, "COMMAND", "Orbit Deck Explorer 2"));
        templateList.add(new TemplateItem(R.drawable.command_6, "COMMAND", "Silver Blazer Director 2"));
        templateList.add(new TemplateItem(R.drawable.command_7, "COMMAND", "White Suit Strategist 2"));
    }

    private void loadSavedFaces() {
        executorService.execute(() -> {
            List<SavedFace> savedFaces = libraryManager.getSavedFaces();
            runOnUiThread(() -> {
                savedFacesAdapter.setSavedFaces(savedFaces);
                if (savedFaces.isEmpty()) {
                    emptyLibraryText.setVisibility(View.VISIBLE);
                    savedFacesRecyclerView.setVisibility(View.GONE);
                } else {
                    emptyLibraryText.setVisibility(View.GONE);
                    savedFacesRecyclerView.setVisibility(View.VISIBLE);
                }
                // Update mapping dropdowns if target image loaded
                if (libraryTargetBitmap != null && !libraryTargetFacesList.isEmpty()) {
                    targetMappingAdapter.updateSavedFaces(savedFaces);
                }
            });
        });
    }

    private void showOverlay(String title, String status) {
        downloadOverlay.setVisibility(View.VISIBLE);
        overlayTitle.setText(title);
        overlayStatus.setText(status);
        overlayPercent.setText("");
        overlayProgress.setIndeterminate(true);
    }

    private void updateOverlay(String status, int progress) {
        overlayStatus.setText(status);
        if (progress >= 0) {
            overlayProgress.setIndeterminate(false);
            overlayProgress.setProgressCompat(progress, true);
            overlayPercent.setText(progress + "%");
        } else {
            overlayProgress.setIndeterminate(true);
            overlayPercent.setText("");
        }
    }

    private void hideOverlay() {
        downloadOverlay.setVisibility(View.GONE);
    }

    private void initModels() {
        btnProcess.setEnabled(false);
        btnLibraryProcess.setEnabled(false);

        executorService.execute(() -> {
            try {
                ModelDownloader downloader = new ModelDownloader(this);
                boolean needsDownload = !downloader.areAllModelsDownloaded();

                runOnUiThread(() -> {
                    if (needsDownload) {
                        showOverlay("Setting up AI Models", "Preparing download...");
                    } else {
                        showOverlay("Loading AI Models", "Initializing...");
                    }
                });

                if (needsDownload) {
                    downloader.setCallback(new ModelDownloader.DownloadCallback() {
                        @Override
                        public void onProgress(String modelName, int progress) {
                            String displayName = getModelDisplayName(modelName);
                            runOnUiThread(() -> updateOverlay("Downloading " + displayName, progress));
                        }

                        @Override
                        public void onComplete(String modelName) {
                            String displayName = getModelDisplayName(modelName);
                            runOnUiThread(() -> updateOverlay(displayName + " downloaded", 100));
                        }

                        @Override
                        public void onError(String modelName, String error) {
                            Log.e(TAG, "Download error: " + modelName + " - " + error);
                        }
                    });
                }

                runOnUiThread(() -> updateOverlay(needsDownload
                        ? "Downloading Face Detector (~16 MB)"
                        : "Loading Face Detector", -1));
                faceDetector = new FaceDetector(this);
                faceDetector.initialize();

                runOnUiThread(() -> updateOverlay(needsDownload
                        ? "Downloading Face Embedder (~166 MB)"
                        : "Loading Face Embedder", -1));
                faceEmbedder = new FaceEmbedder(this);
                faceEmbedder.initialize();

                runOnUiThread(() -> updateOverlay(needsDownload
                        ? "Downloading Face Swapper (~553 MB)"
                        : "Loading Face Swapper", -1));
                faceSwapper = new FaceSwapper(this);
                faceSwapper.initialize();

                processor = new FaceFusionProcessor(faceDetector, faceEmbedder, faceSwapper);

                runOnUiThread(() -> {
                    hideOverlay();
                    btnProcess.setEnabled(true);
                    btnLibraryProcess.setEnabled(true);
                    Toast.makeText(this, "All models loaded!", Toast.LENGTH_SHORT).show();
                    if (targetBitmap != null) {
                        detectTargetFacesAsync(targetBitmap);
                    }
                    if (libraryTargetBitmap != null) {
                        detectLibraryTargetFacesAsync(libraryTargetBitmap);
                    }
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    hideOverlay();
                    showError("Failed to load models.\n\n" +
                            "Please check:\n" +
                            "1. Internet connection is active\n" +
                            "2. At least 800MB free storage\n" +
                            "3. Firewall allows connections to HuggingFace\n\n" +
                            "Error: " + e.getMessage());
                });
            }
        });
    }

    private String getModelDisplayName(String modelName) {
        switch (modelName) {
            case "det_10g.onnx": return "Face Detector";
            case "w600k_r50.onnx": return "Face Embedder";
            case "inswapper_128.onnx": return "Face Swapper";
            default: return modelName;
        }
    }

    private void setupListeners() {
        // Mode Switcher Listener
        modeToggleGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            if (checkedId == R.id.btnModeStandard) {
                standardSwapContainer.setVisibility(View.VISIBLE);
                librarySwapContainer.setVisibility(View.GONE);
            } else if (checkedId == R.id.btnModeLibrary) {
                standardSwapContainer.setVisibility(View.GONE);
                librarySwapContainer.setVisibility(View.VISIBLE);
                loadSavedFaces();
            }
        });

        // Standard Swap Listeners
        btnTakeASelfie.setOnClickListener(v -> takeSelfie());

        btnSelectSourceLocal.setOnClickListener(v -> {
            currentImageTarget = ImagePickerTarget.STANDARD_SOURCE;
            openImagePicker();
        });

        btnSelectSourceUrl.setOnClickListener(v -> {
            currentImageTarget = ImagePickerTarget.STANDARD_SOURCE;
            showUrlInputDialog();
        });

        btnSelectTargetLocal.setOnClickListener(v -> {
            currentImageTarget = ImagePickerTarget.STANDARD_TARGET;
            openImagePicker();
        });

        btnSelectTargetUrl.setOnClickListener(v -> {
            currentImageTarget = ImagePickerTarget.STANDARD_TARGET;
            showUrlInputDialog();
        });

        btnProcess.setOnClickListener(v -> processFaceFusion());
        btnReset.setOnClickListener(v -> resetStandardSession());

        btnBackToTemplates.setOnClickListener(v -> {
            cameraCard.setVisibility(isFaceSwapMode ? View.GONE : View.VISIBLE);
            stopCamera();
            btnProcess.setVisibility(View.GONE);
            btnReset.setVisibility(View.GONE);

            templateCard.setVisibility(isFaceSwapMode ? View.VISIBLE : View.GONE);

            if (targetBitmap != null) {
                targetBitmap.recycle();
                targetBitmap = null;
            }
            targetImageView.setImageDrawable(null);
            targetImageView.setFaces(null);
            targetFacesList.clear();

            targetFaceChipGroup.removeAllViews();
            targetFaceStatusText.setVisibility(View.GONE);
            targetFaceChipScrollView.setVisibility(View.GONE);
        });

        // Face Library Listeners
        btnAddSavedFace.setOnClickListener(v -> showAddSavedFaceSourceDialog());

        btnSelectLibraryTargetLocal.setOnClickListener(v -> {
            currentImageTarget = ImagePickerTarget.LIBRARY_TARGET;
            openImagePicker();
        });

        btnSelectLibraryTargetUrl.setOnClickListener(v -> {
            currentImageTarget = ImagePickerTarget.LIBRARY_TARGET;
            showUrlInputDialog();
        });

        btnLibraryProcess.setOnClickListener(v -> processLibraryFaceFusion());
        btnLibraryReset.setOnClickListener(v -> resetLibrarySession());

        // Result & Preview Listeners
        btnSaveResult.setOnClickListener(v -> saveResult());
        btnShareResult.setOnClickListener(v -> shareResult());
        btnPrintResult.setOnClickListener(v -> printResult());

        sourceImageView.setOnClickListener(v -> openImagePreview(sourceBitmap));
        resultImageView.setOnClickListener(v -> openImagePreview(resultBitmap));
        targetImageView.setOnFaceSelectedListener(selectedIndices -> syncChipsWithOverlay());
    }

    private void SelectedToast(Context ctx, CharSequence text){
        //Toast.makeText(ctx, text + " Selected", Toast.LENGTH_SHORT).show();
    }

    private void openImagePreview(Bitmap bitmap) {
        if (bitmap == null) return;
        ImagePreviewActivity.setPendingBitmap(bitmap);
        startActivity(new Intent(this, ImagePreviewActivity.class));
    }

    private void resetStandardSession() {
        if (sourceBitmap != null) { sourceBitmap.recycle(); sourceBitmap = null; }
        if (targetBitmap != null) { targetBitmap.recycle(); targetBitmap = null; }
        if (resultBitmap != null) { resultBitmap.recycle(); resultBitmap = null; }
        if (originResultBitmap != null) { originResultBitmap.recycle(); originResultBitmap = null; }

        sourceImageView.setImageDrawable(null);
        targetImageView.setImageDrawable(null);
        targetImageView.setFaces(null);
        targetFacesList.clear();

        cameraCard.setVisibility(isFaceSwapMode ? View.GONE : View.VISIBLE);
        btnCapture.setEnabled(true);
        stopCamera();

        templateCard.setVisibility(isFaceSwapMode ? View.VISIBLE : View.GONE);
        btnProcess.setVisibility(View.GONE);
        btnReset.setVisibility(View.GONE);
        sourceImageView.setVisibility(View.GONE);

        targetFaceChipGroup.removeAllViews();
        targetFaceStatusText.setVisibility(View.GONE);
        targetFaceChipScrollView.setVisibility(View.GONE);

        resultImageView.setImageDrawable(null);
        resultCard.setVisibility(View.GONE);

        nestedScrollView.setVisibility(View.GONE);
        showScreenSaver();
        startInactivityTimer();

        stopAnimationVideo();
        animVideoContainer.setVisibility(View.GONE);

        for (Bitmap b : capturedPhotosList) {
            if (b != null && !b.isRecycled()) b.recycle();
        }
        capturedPhotosList.clear();
        targetTemplatesList.clear();
        setPreviewImage(null);
        currentReplaceIndex = -1;
        multiPhotoTrackerLayout.setVisibility((currentLayout == LayoutType.NONE || currentLayout == LayoutType.NEWSPAPER || currentLayout == LayoutType.MAGAZINE) ? View.GONE : View.VISIBLE);

        if (resultPlayer != null) {
            resultPlayer.stop();
        }
        resultVideoView.setVisibility(View.GONE);
        resultImageView.setVisibility(View.VISIBLE);
    }

    private void resetLibrarySession() {
        if (libraryTargetBitmap != null) { libraryTargetBitmap.recycle(); libraryTargetBitmap = null; }
        if (resultBitmap != null) { resultBitmap.recycle(); resultBitmap = null; }
        if (originResultBitmap != null) { originResultBitmap.recycle(); originResultBitmap = null; }

        libraryTargetImageView.setImageDrawable(null);
        libraryTargetImageView.setFaces(null);
        libraryTargetFacesList.clear();

        libraryTargetStatusText.setVisibility(View.GONE);
        targetMappingRecyclerView.setVisibility(View.GONE);
        targetMappingAdapter.setData(null, null, null);

        resultImageView.setImageDrawable(null);
        resultCard.setVisibility(View.GONE);
    }

    private void openImagePicker() {
        Intent intent = new Intent(Intent.ACTION_PICK);
        intent.setType("image/*");
        imagePickerLauncher.launch(intent);
    }

    private void showAddSavedFaceSourceDialog() {
        String[] options = {"Local Gallery Image", "Image URL"};
        new AlertDialog.Builder(this)
                .setTitle("Add Face to Library")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        currentImageTarget = ImagePickerTarget.ADD_SAVED_FACE;
                        openImagePicker();
                    } else {
                        currentImageTarget = ImagePickerTarget.ADD_SAVED_FACE;
                        showUrlInputDialog();
                    }
                })
                .show();
    }

    private void showUrlInputDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Enter Image URL");

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("https://example.com/image.jpg");
        builder.setView(input);

        builder.setPositiveButton("Load", (dialog, which) -> {
            String url = input.getText().toString().trim();
            if (!url.isEmpty()) {
                loadImageFromUrl(url, currentImageTarget);
            } else {
                Toast.makeText(this, "Please enter a valid URL", Toast.LENGTH_SHORT).show();
            }
        });

        builder.setNegativeButton("Cancel", (dialog, which) -> dialog.cancel());
        builder.show();
    }

    private void loadImageFromUri(Uri uri, ImagePickerTarget target) {
        executorService.execute(() -> {
            try {
                InputStream inputStream = getContentResolver().openInputStream(uri);
                Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
                inputStream.close();

                if (bitmap.getConfig() != Bitmap.Config.ARGB_8888) {
                    Bitmap converted = bitmap.copy(Bitmap.Config.ARGB_8888, false);
                    bitmap.recycle();
                    bitmap = converted;
                }

                if (bitmap.getWidth() > 1024 || bitmap.getHeight() > 1024) {
                    bitmap = ImageUtils.resizeImage(bitmap, 1024);
                }

                Bitmap finalBitmap = bitmap;
                runOnUiThread(() -> handleLoadedImage(finalBitmap, target));
            } catch (IOException e) {
                e.printStackTrace();
                runOnUiThread(() -> showError("Failed to load image: " + e.getMessage()));
            }
        });
    }

    private void loadImageFromUrl(String url, ImagePickerTarget target) {
        progressBar.setVisibility(View.VISIBLE);

        executorService.execute(() -> {
            try {
                FutureTarget<Bitmap> futureTarget = Glide.with(this)
                        .asBitmap()
                        .load(url)
                        .submit();

                Bitmap bitmap = futureTarget.get();

                if (bitmap.getConfig() != Bitmap.Config.ARGB_8888) {
                    Bitmap converted = bitmap.copy(Bitmap.Config.ARGB_8888, false);
                    bitmap.recycle();
                    bitmap = converted;
                }

                if (bitmap.getWidth() > 1024 || bitmap.getHeight() > 1024) {
                    bitmap = ImageUtils.resizeImage(bitmap, 1024);
                }

                Bitmap finalBitmap = bitmap;
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    handleLoadedImage(finalBitmap, target);
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    showError("Failed to load image from URL: " + e.getMessage());
                });
            }
        });
    }

    private void handleLoadedImage(Bitmap bitmap, ImagePickerTarget target) {
        switch (target) {
            case STANDARD_SOURCE:
                sourceBitmap = bitmap;
                sourceImageView.setImageBitmap(bitmap);

                if (bitmap != null){
                    sourceImageView.setVisibility(View.VISIBLE);
                }
                break;
            case STANDARD_TARGET:
                targetBitmap = bitmap;
                targetImageView.setImageBitmap(bitmap);
                detectTargetFacesAsync(bitmap);
                break;
            case ADD_SAVED_FACE:
                processAddFaceToLibraryAsync(bitmap);
                break;
            case LIBRARY_TARGET:
                libraryTargetBitmap = bitmap;
                libraryTargetImageView.setImageBitmap(bitmap);
                detectLibraryTargetFacesAsync(bitmap);
                break;
        }
    }

    private void processAddFaceToLibraryAsync(Bitmap bitmap) {
        if (faceDetector == null || faceEmbedder == null) {
            Toast.makeText(this, "AI models are still loading, please wait", Toast.LENGTH_SHORT).show();
            return;
        }

        showOverlay("Adding Face to Library", "Detecting face and extracting features...");

        executorService.execute(() -> {
            try {
                List<FaceDetector.Face> faces = faceDetector.detectFaces(bitmap);
                if (faces.isEmpty()) {
                    runOnUiThread(() -> {
                        hideOverlay();
                        showError("No face detected in the selected image. Please choose an image with a clear face.");
                    });
                    return;
                }

                if (faces.size() == 1) {
                    extractAndPromptSaveFace(bitmap, faces.get(0));
                } else {
                    runOnUiThread(() -> {
                        hideOverlay();
                        showMultiFaceSelectionDialogForLibrary(bitmap, faces);
                    });
                }
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    hideOverlay();
                    showError("Failed to process face: " + e.getMessage());
                });
            }
        });
    }

    private void showMultiFaceSelectionDialogForLibrary(Bitmap bitmap, List<FaceDetector.Face> faces) {
        String[] items = new String[faces.size()];
        for (int i = 0; i < faces.size(); i++) {
            items[i] = "👤 Face " + (i + 1) + " (Confidence: " + Math.round(faces.get(i).score * 100) + "%)";
        }

        new AlertDialog.Builder(this)
                .setTitle("Select Face to Save")
                .setItems(items, (dialog, which) -> {
                    showOverlay("Adding Face to Library", "Extracting face features...");
                    executorService.execute(() -> {
                        try {
                            extractAndPromptSaveFace(bitmap, faces.get(which));
                        } catch (Exception e) {
                            e.printStackTrace();
                            runOnUiThread(() -> {
                                hideOverlay();
                                showError("Failed to extract face: " + e.getMessage());
                            });
                        }
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void extractAndPromptSaveFace(Bitmap bitmap, FaceDetector.Face face) throws Exception {
        // Align face and extract embedding
        Bitmap alignedFace = ImageUtils.alignFace(bitmap, face.landmarks, 112);
        float[] embedding = faceEmbedder.getEmbedding(alignedFace);
        alignedFace.recycle(); // Free aligned face memory immediately

        // Crop face for thumbnail
        Bitmap faceCrop = cropFaceCrop(bitmap, face.bbox);

        runOnUiThread(() -> {
            hideOverlay();
            promptFaceNameAndSave(faceCrop, embedding);
        });
    }

    private Bitmap cropFaceCrop(Bitmap src, RectF bbox) {
        try {
            int left = Math.max(0, (int) bbox.left);
            int top = Math.max(0, (int) bbox.top);
            int right = Math.min(src.getWidth(), (int) bbox.right);
            int bottom = Math.min(src.getHeight(), (int) bbox.bottom);

            int width = right - left;
            int height = bottom - top;

            if (width > 0 && height > 0) {
                return Bitmap.createBitmap(src, left, top, width, height);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return src;
    }

    private void promptFaceNameAndSave(Bitmap faceCrop, float[] embedding) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Name Saved Face");

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setHint("e.g. John, Mom, Actor");
        builder.setView(input);

        builder.setPositiveButton("Save", (dialog, which) -> {
            String name = input.getText().toString().trim();
            if (name.isEmpty()) {
                name = "Face " + (savedFacesAdapter.getItemCount() + 1);
            }
            final String finalName = name;
            executorService.execute(() -> {
                libraryManager.saveFace(finalName, faceCrop, embedding);
                runOnUiThread(() -> {
                    Toast.makeText(this, "Saved face '" + finalName + "' to library!", Toast.LENGTH_SHORT).show();
                    loadSavedFaces();
                });
            });
        });

        builder.setNegativeButton("Cancel", (dialog, which) -> dialog.cancel());
        builder.show();
    }

    @Override
    public void onEditFaceName(SavedFace face) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Rename Saved Face");

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setText(face.getName());
        builder.setView(input);

        builder.setPositiveButton("Update", (dialog, which) -> {
            String newName = input.getText().toString().trim();
            if (!newName.isEmpty()) {
                executorService.execute(() -> {
                    libraryManager.updateFaceName(face.getId(), newName);
                    runOnUiThread(this::loadSavedFaces);
                });
            }
        });

        builder.setNegativeButton("Cancel", (dialog, which) -> dialog.cancel());
        builder.show();
    }

    @Override
    public void onDeleteFace(SavedFace face) {
        new AlertDialog.Builder(this)
                .setTitle("Delete Face")
                .setMessage("Are you sure you want to delete '" + face.getName() + "' from your face library?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    executorService.execute(() -> {
                        libraryManager.deleteFace(face.getId());
                        runOnUiThread(this::loadSavedFaces);
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void detectTargetFacesAsync(Bitmap bitmap) {
        if (faceDetector == null || bitmap == null) return;
        executorService.execute(() -> {
            try {
                List<FaceDetector.Face> faces = faceDetector.detectFaces(bitmap);
                runOnUiThread(() -> updateTargetFaceSelectionUI(faces));
            } catch (Exception e) {
                Log.e(TAG, "Error detecting target faces", e);
                runOnUiThread(() -> {
                    if (targetFaceStatusText != null) targetFaceStatusText.setVisibility(View.GONE);
                    if (targetFaceChipScrollView != null) targetFaceChipScrollView.setVisibility(View.GONE);
                });
            }
        });
    }

    private boolean isSyncingChips = false;

    private void updateTargetFaceSelectionUI(List<FaceDetector.Face> faces) {
        targetFacesList = (faces != null) ? faces : new ArrayList<>();
        targetImageView.setFaces(targetFacesList);

        targetFaceChipGroup.removeAllViews();
        targetFaceChipGroup.setOnCheckedStateChangeListener(null);

        if (targetFacesList.isEmpty()) {
            targetFaceStatusText.setText("No face detected in target image");
            //targetFaceStatusText.setVisibility(View.VISIBLE);
            targetFaceChipScrollView.setVisibility(View.GONE);
            return;
        }

        //targetFaceStatusText.setVisibility(View.VISIBLE);

        if (targetFacesList.size() == 1) {
            targetFaceStatusText.setText("1 face detected in target image:");
            //targetFaceChipScrollView.setVisibility(View.VISIBLE);

            Chip chip = createFaceChip("👤 Face 1", 0);
            chip.setChecked(true);
            targetFaceChipGroup.addView(chip);
        } else {
            targetFaceStatusText.setText(targetFacesList.size() + " faces detected. Tap faces on image or chips below to toggle:");
            //targetFaceChipScrollView.setVisibility(View.VISIBLE);

            Chip allChip = createFaceChip("✨ Select All (" + targetFacesList.size() + ")", -1);
            allChip.setChecked(true);
            targetFaceChipGroup.addView(allChip);

            for (int i = 0; i < targetFacesList.size(); i++) {
                Chip chip = createFaceChip("👤 Face " + (i + 1), i);
                chip.setChecked(true);
                targetFaceChipGroup.addView(chip);
            }
        }

        for (int i = 0; i < targetFaceChipGroup.getChildCount(); i++) {
            View child = targetFaceChipGroup.getChildAt(i);
            if (child instanceof Chip && child.getTag() instanceof Integer) {
                Chip chip = (Chip) child;
                int index = (Integer) chip.getTag();
                chip.setOnClickListener(v -> {
                    if (isSyncingChips) return;
                    if (index == -1) {
                        if (chip.isChecked()) {
                            targetImageView.setSelectedFaceIndex(-1);
                        } else {
                            targetImageView.setSelectedFaceIndices(new HashSet<>());
                        }
                    } else {
                        targetImageView.toggleFaceIndex(index);
                    }
                    syncChipsWithOverlay();
                });
            }
        }
    }

    private Chip createFaceChip(String label, int index) {
        Chip chip = new Chip(this);
        chip.setText(label);
        chip.setCheckable(true);
        chip.setClickable(true);
        chip.setTag(index);
        chip.setId(View.generateViewId());
        return chip;
    }

    private void syncChipsWithOverlay() {
        if (targetFaceChipGroup == null || targetFacesList == null) return;
        isSyncingChips = true;
        Set<Integer> selected = targetImageView.getSelectedFaceIndices();
        boolean allSelected = (selected.size() == targetFacesList.size() && !targetFacesList.isEmpty());

        for (int i = 0; i < targetFaceChipGroup.getChildCount(); i++) {
            View child = targetFaceChipGroup.getChildAt(i);
            if (child instanceof Chip && child.getTag() instanceof Integer) {
                Chip chip = (Chip) child;
                int tag = (Integer) chip.getTag();
                if (tag == -1) {
                    chip.setChecked(allSelected);
                } else {
                    chip.setChecked(selected.contains(tag));
                }
            }
        }
        isSyncingChips = false;
    }

    private void detectLibraryTargetFacesAsync(Bitmap bitmap) {
        if (faceDetector == null || bitmap == null) return;
        executorService.execute(() -> {
            try {
                List<FaceDetector.Face> faces = faceDetector.detectFaces(bitmap);
                libraryTargetFacesList = (faces != null) ? faces : new ArrayList<>();
                List<SavedFace> savedFaces = libraryManager.getSavedFaces();

                runOnUiThread(() -> {
                    libraryTargetImageView.setFaces(libraryTargetFacesList);
                    if (libraryTargetFacesList.isEmpty()) {
                        libraryTargetStatusText.setText("No face detected in target image");
                        libraryTargetStatusText.setVisibility(View.VISIBLE);
                        targetMappingRecyclerView.setVisibility(View.GONE);
                    } else {
                        libraryTargetStatusText.setText(libraryTargetFacesList.size() + " face(s) detected. Choose a saved face for each:");
                        libraryTargetStatusText.setVisibility(View.VISIBLE);
                        targetMappingRecyclerView.setVisibility(View.VISIBLE);
                        targetMappingAdapter.setData(bitmap, libraryTargetFacesList, savedFaces);
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Error detecting library target faces", e);
                runOnUiThread(() -> {
                    libraryTargetStatusText.setVisibility(View.GONE);
                    targetMappingRecyclerView.setVisibility(View.GONE);
                });
            }
        });
    }

    private void processFaceFusion() {
        if (sourceBitmap == null || targetBitmap == null) {
            Toast.makeText(this, "Please select both source and target images",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        if (processor == null) {
            Toast.makeText(this, "Models are still loading, please wait",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        final Set<Integer> selectedFaceIndices = targetImageView.getSelectedFaceIndices();
        if (selectedFaceIndices == null || selectedFaceIndices.isEmpty()) {
            Toast.makeText(this, "Please select at least one target face to swap",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        btnProcess.setEnabled(false);
        resultCard.setVisibility(View.GONE);
        //showOverlay("Swapping Faces", "Processing face swap...");

        executorService.execute(() -> {
            try {
                runOnUiThread(() -> {
                    updateOverlay("Processing face swap...", -1);
                    animVideoContainer.setVisibility(View.VISIBLE);
                    startAnimationVideo();
                });

                Bitmap result = processor.processFaceFusion(sourceBitmap, targetBitmap, selectedFaceIndices);
                resultBitmap = result;
                originResultBitmap = result;

                runOnUiThread(() -> {
                    hideOverlay();
                    cameraCard.setVisibility(View.GONE);

                    btnProcess.setEnabled(true);
                    btnProcess.setVisibility(View.GONE);
                    resultImageView.setImageBitmap(result);
                    resultCard.setVisibility(View.VISIBLE);
                    btnReset.setVisibility(View.VISIBLE);

                    stopAnimationVideo();
                    animVideoContainer.setVisibility(View.GONE);

                    if (originResultBitmap != null) {
                        processCapturedPhoto();
                    }

                    Toast.makeText(this, "Face swap completed!", Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    hideOverlay();
                    btnProcess.setEnabled(true);
                    stopAnimationVideo();
                    animVideoContainer.setVisibility(View.GONE);
                    showError("Face fusion failed: " + e.getMessage());
                });
            }
        });
    }

    private void processMultiFaceFusion() {
        if (capturedPhotosList.isEmpty() || targetTemplatesList.isEmpty()) {
            Toast.makeText(this, "Photo or template data is empty", Toast.LENGTH_SHORT).show();
            return;
        }

        if (processor == null) {
            Toast.makeText(this, "Models are still loading, please wait", Toast.LENGTH_SHORT).show();
            return;
        }

        swappedPhotosList.clear();
        btnProcess.setEnabled(false);
        resultCard.setVisibility(View.GONE);

        executorService.execute(() -> {
            try {
                runOnUiThread(() -> {
                    updateOverlay("Proessing multi-fae swap...", -1);
                    animVideoContainer.setVisibility(View.VISIBLE);
                    startAnimationVideo();
                });

                // Loop process face swap for each photo
                for (int i = 0; i < capturedPhotosList.size(); i++) {
                    Bitmap currentSource = capturedPhotosList.get(i);
                    Bitmap currentTarget = targetTemplatesList.get(i);

                    // Detect face on the target template
                    List<FaceDetector.Face> targetFaces = faceDetector.detectFaces(currentTarget);
                    Set<Integer> allTargetIndices = new HashSet<>();
                    if (targetFaces != null) {
                        for (int j = 0; j < targetFaces.size(); j++) {
                            allTargetIndices.add(j);
                        }
                    }

                    Bitmap swappedResult = currentSource;
                    if (!allTargetIndices.isEmpty()) {
                        swappedResult = processor.processFaceFusion(currentSource, currentTarget, allTargetIndices);
                    }

                    swappedPhotosList.add(swappedResult);
                }

                // Render final layout
                Bitmap finalLayout = generateFinalLayoutBitmap(swappedPhotosList, currentLayout);
                resultBitmap = finalLayout;
                originResultBitmap = finalLayout;

                runOnUiThread(() -> {
                    hideOverlay();
                    cameraCard.setVisibility(View.GONE);
                    multiPhotoTrackerLayout.setVisibility(View.GONE);

                    btnProcess.setEnabled(true);
                    btnProcess.setVisibility(View.GONE);
                    resultImageView.setImageBitmap(finalLayout);
                    resultCard.setVisibility(View.VISIBLE);
                    btnReset.setVisibility(View.VISIBLE);

                    stopAnimationVideo();
                    animVideoContainer.setVisibility(View.GONE);

                    if (originResultBitmap != null) {
                        processCapturedPhoto();
                    }
                    Toast.makeText(this, "Multi Face Swap (Offline) completed!", Toast.LENGTH_SHORT).show();

                    generateBoomerang(swappedPhotosList);
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    hideOverlay();
                    btnProcess.setEnabled(true);
                    btnCapture.setEnabled(true);
                    stopAnimationVideo();
                    animVideoContainer.setVisibility(View.GONE);
                    showError("Face fusion failed: " + e.getMessage());
                });
            }
        });
    }

    private void processLibraryFaceFusion() {
        if (libraryTargetBitmap == null) {
            Toast.makeText(this, "Please select a target picture first", Toast.LENGTH_SHORT).show();
            return;
        }

        if (processor == null) {
            Toast.makeText(this, "Models are still loading, please wait", Toast.LENGTH_SHORT).show();
            return;
        }

        Map<Integer, SavedFace> selectedMapping = targetMappingAdapter.getSelectedMapping();
        if (selectedMapping.isEmpty()) {
            Toast.makeText(this, "Please select at least one face from your library to swap into the target picture",
                    Toast.LENGTH_LONG).show();
            return;
        }

        Map<Integer, float[]> embeddingMap = new HashMap<>();
        for (Map.Entry<Integer, SavedFace> entry : selectedMapping.entrySet()) {
            if (entry.getValue() != null) {
                embeddingMap.put(entry.getKey(), entry.getValue().getEmbedding());
            }
        }

        if (embeddingMap.isEmpty()) {
            Toast.makeText(this, "No library faces mapped for swapping", Toast.LENGTH_SHORT).show();
            return;
        }

        btnLibraryProcess.setEnabled(false);
        resultCard.setVisibility(View.GONE);
        showOverlay("Swapping Faces with Library", "Swapping mapped faces into target picture...");

        executorService.execute(() -> {
            try {
                runOnUiThread(() -> updateOverlay("Swapping mapped faces...", -1));
                Bitmap result = processor.processFaceFusionWithMapping(libraryTargetBitmap, embeddingMap);
                resultBitmap = result;
                originResultBitmap = result;

                runOnUiThread(() -> {
                    hideOverlay();
                    btnLibraryProcess.setEnabled(true);
                    resultImageView.setImageBitmap(result);
                    resultCard.setVisibility(View.VISIBLE);
                    Toast.makeText(this, "Multi-face library swap completed!", Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    hideOverlay();
                    btnLibraryProcess.setEnabled(true);
                    showError("Face fusion with library failed: " + e.getMessage());
                });
            }
        });
    }

    private void processOnlineFaceSwap() {
        if (sourceBitmap == null || targetBitmap == null) {
            Toast.makeText(this, "Please select both source and target images",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        executorService.execute(() -> {
            try {
                // Resize photo from the camera
                Bitmap processedSource = sourceBitmap;
                if (processedSource.getWidth() > 1024 || processedSource.getHeight() > 1024) {
                    processedSource = ImageUtils.resizeImage(processedSource, 1024);
                }

                // Covert target and source bitmap to Base64
                String targetBase64 = ImageUtils.bitmapToBase64(targetBitmap);
                String sourceBase64 = ImageUtils.bitmapToBase64(processedSource);

                RunPodModels.Request request = new RunPodModels.Request(sourceBase64, targetBase64);
                String authHeader = "Bearer " + RUNPOD_API_KEY;

                // Call API /run to create a job
                ApiClient.getRunPodApi().startJob(RUNPOD_ENDPOINT_ID, authHeader, request)
                        .enqueue(new retrofit2.Callback<RunPodModels.Response>() {
                            @Override
                            public void onResponse(retrofit2.Call<RunPodModels.Response> call, retrofit2.Response<RunPodModels.Response> response) {
                                if (response.isSuccessful() && response.body() != null) {
                                    String jobId = response.body().id;
                                    if (jobId != null && !jobId.isEmpty()) {
                                        startPollingStatus(jobId);
                                        Log.i("Run Pod", "Job ID received: " + jobId);
                                        Log.i("Run Pod", "Job already started");

                                        // UI - Show loading bar
                                        runOnUiThread(() -> {
                                            animVideoContainer.setVisibility(View.VISIBLE);
                                            startAnimationVideo();
                                        });
                                    } else {
                                        runOnUiThread(() -> {
                                            stopAnimationVideo();
                                            animVideoContainer.setVisibility(View.GONE);
                                            Toast.makeText(MainActivity.this, "Failed get Job ID", Toast.LENGTH_SHORT).show();
                                        });
                                    }
                                } else {
                                    runOnUiThread(() -> {
                                        stopAnimationVideo();
                                        animVideoContainer.setVisibility(View.GONE);
                                        Toast.makeText(MainActivity.this, "Error Server: " + response.code(), Toast.LENGTH_SHORT).show();
                                    });
                                }
                            }

                            @Override
                            public void onFailure(retrofit2.Call<RunPodModels.Response> call, Throwable t) {
                                runOnUiThread(() -> {
                                    stopAnimationVideo();
                                    animVideoContainer.setVisibility(View.GONE);
                                    Toast.makeText(MainActivity.this, "Connection Failed: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                                });
                            }
                        });

            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    stopAnimationVideo();
                    animVideoContainer.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, "There's an error while processing: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    // Polling to check status (Each 2 seconds)
    private void startPollingStatus(String jobId) {
        pollCount = 0;
        String authHeader = "Bearer " + RUNPOD_API_KEY;

        pollRunnable = new Runnable() {
            @Override
            public void run() {
                pollCount++;
                if (pollCount > MAX_POLL_ATTEMPTS) {
                    Log.d("Run Pod", "Process takes to long");
                    stopPolling();

                    runOnUiThread(() -> {
                        // UI
                        hideOverlay();
                        btnProcess.setEnabled(true);
                        stopAnimationVideo();
                        animVideoContainer.setVisibility(View.GONE);
                        Toast.makeText(MainActivity.this, "The process takes to long (Timeout)", Toast.LENGTH_SHORT).show();
                    });
                    return;
                }

                ApiClient.getRunPodApi().checkStatus(RUNPOD_ENDPOINT_ID, jobId, authHeader)
                        .enqueue(new retrofit2.Callback<RunPodModels.Response>() {
                            @Override
                            public void onResponse(retrofit2.Call<RunPodModels.Response> call, retrofit2.Response<RunPodModels.Response> response) {
                                if (response.isSuccessful() && response.body() != null) {
                                    String status = response.body().status;

                                    if ("COMPLETED".equalsIgnoreCase(status)) {
                                        stopPolling();
                                        if (response.body().output != null && response.body().output.image != null) {
                                            // SUCCEED! Decode result Base64
                                            Bitmap result = ImageUtils.base64ToBitmap(response.body().output.image);
                                            resultBitmap = result;
                                            originResultBitmap = result;
                                            Log.i("Run Pod", "Face swap completed!");

                                            runOnUiThread(() -> {
                                                // Show to Image View
                                                resultImageView.setImageBitmap(result);

                                                // UI
                                                hideOverlay();
                                                cameraCard.setVisibility(View.GONE);
                                                stopCamera();

                                                btnProcess.setEnabled(true);
                                                btnProcess.setVisibility(View.GONE);
                                                resultCard.setVisibility(View.VISIBLE);
                                                btnReset.setVisibility(View.VISIBLE);

                                                stopAnimationVideo();
                                                animVideoContainer.setVisibility(View.GONE);

                                                if (originResultBitmap != null) {
                                                    processCapturedPhoto();
                                                }

                                                Toast.makeText(MainActivity.this, "Face swap completed!", Toast.LENGTH_SHORT).show();
                                            });
                                        }
                                    } else if ("FAILED".equalsIgnoreCase(status) || "CANCELLED".equalsIgnoreCase(status)) {
                                        stopPolling();
                                        String errorMsg = (response.body().output != null) ? response.body().output.error : "Failed to process";
                                        Log.e("Run Pod", "Face swap online failed: " + errorMsg);

                                        runOnUiThread(() -> {
                                            // UI
                                            hideOverlay();
                                            btnProcess.setEnabled(true);
                                            stopAnimationVideo();
                                            animVideoContainer.setVisibility(View.GONE);
                                            showError("Face swap online failed: " + errorMsg);
                                        });
                                    } else {
                                        // IN_QUEUE or IN_PROGRESS, call again after 2 sec
                                        Log.i("Run Pod", "Face Swap in progress!");
                                        pollHandler.postDelayed(pollRunnable, 2000);
                                    }
                                } else {
                                    Log.e("Run Pod", "Response Error: " + response.code() + " - " + response.message());
                                    stopPolling();
                                    runOnUiThread(() -> {
                                        stopAnimationVideo();
                                        animVideoContainer.setVisibility(View.GONE);
                                        Toast.makeText(MainActivity.this, "Check Status Error: " + response.code(), Toast.LENGTH_SHORT).show();
                                    });
                                }
                            }

                            @Override
                            public void onFailure(retrofit2.Call<RunPodModels.Response> call, Throwable t) {
                                // If connection error when checking, will try again until timeout
                                Log.e("Run Pod", "Network Failure: " + t.getMessage());
                                pollHandler.postDelayed(pollRunnable, 2000);
                            }
                        });

            }
        };

        pollHandler.post(pollRunnable);
    }

    private void stopPolling(){
        if (pollRunnable != null) {
            pollHandler.removeCallbacks(pollRunnable);
        }
    }

    private void setupCameraFilterChips() {
        if (cameraFilterChipGroup == null) return;

        cameraFilterChipGroup.removeAllViews();

        for (FilterType filter : FilterType.values()) {
            com.google.android.material.chip.Chip chip = new com.google.android.material.chip.Chip(this);
            chip.setText(filter.name());
            chip.setCheckable(true);
            chip.setClickable(true);

            chip.setChipBackgroundColorResource(com.google.android.material.R.color.mtrl_chip_background_color);

            if (filter == currentFilter) {
                chip.setChecked(true);
            }

            chip.setOnClickListener(v -> {
                currentFilter = filter;

                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putString(KEY_FILTER, filter.name())
                        .apply();

                if (originResultBitmap != null) {
                    processCapturedPhoto();
                }

                Toast.makeText(MainActivity.this, "Filter switched to: " + filter.name(), Toast.LENGTH_SHORT).show();
            });

            cameraFilterChipGroup.addView(chip);
        }
    }
    private void setupLayoutSelectorChips() {
        if (layoutSelectorChipGroup == null) return;

        layoutSelectorChipGroup.removeAllViews();

        for (LayoutType layout : LayoutType.values()) {
            com.google.android.material.chip.Chip chip = new com.google.android.material.chip.Chip(this);
            chip.setText(layout.name());
            chip.setCheckable(true);
            chip.setClickable(true);

            chip.setChipBackgroundColorResource(com.google.android.material.R.color.mtrl_chip_background_color);

            if (layout == currentLayout) {
                chip.setChecked(true);
            }

            chip.setOnClickListener(v -> {
                currentLayout = layout;
                maxPhotosRequired = layout.getRequiredPhotos();

                boolean hasResult = (resultCard.getVisibility() == View.VISIBLE)
                        || (!capturedPhotosList.isEmpty() && capturedPhotosList.size() == maxPhotosRequired);

                if (hasResult){
                    processCapturedPhoto();
                } else {
                    capturedPhotosList.clear();
                    targetTemplatesList.clear();
                    currentReplaceIndex = -1;
                    setPreviewImage(null);
                    updateThumbnailUI();
                }

                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putString(KEY_LAYOUT, layout.name())
                        .apply();

                Toast.makeText(MainActivity.this, "Layout switched to: " + layout.name(), Toast.LENGTH_SHORT).show();
            });

            layoutSelectorChipGroup.addView(chip);
        }
    }

    private Bitmap applyColorFilter(Bitmap originalBitmap, FilterType type) {
        if (type == FilterType.NORMAL)
            return originalBitmap;

        Bitmap result = Bitmap.createBitmap(originalBitmap.getWidth(), originalBitmap.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        Paint paint = new Paint();
        ColorMatrix colorMatrix = new ColorMatrix();

        switch (type) {
            case GRAYSCALE:
                colorMatrix.setSaturation(0);
                break;
            case SEPIA:
                colorMatrix.setSaturation(0);
                ColorMatrix sepiaMatrix = new ColorMatrix();
                sepiaMatrix.setScale(1.2f, 1.0f, 0.8f, 1.0f);
                colorMatrix.postConcat(sepiaMatrix);
                break;
            case INVERT:
                colorMatrix.set(new float[] {
                        -1.0f, 0, 0, 0, 255, // Red
                        0, -1.0f, 0, 0, 255, // Green
                        0, 0, -1.0f, 0, 255, // Blue
                        0, 0, 0, 1.0f, 0     // Alpha
                });
                break;
            case WARM:
                colorMatrix.setScale(1.2f, 1.1f, 0.9f, 1.0f);
                break;
            case BLACK_AND_WHITE:
                colorMatrix.setSaturation(0);
                float contrast = 1.5f;
                float translate = (-.5f * contrast + .5f) * 255f;
                ColorMatrix contrastMatrix = new ColorMatrix(new float[] {
                        contrast, 0, 0, 0, translate,
                        0, contrast, 0, 0, translate,
                        0, 0, contrast, 0, translate,
                        0, 0, 0, 1, 0
                });
                colorMatrix.postConcat(contrastMatrix);
                break;
            case VINTAGE:
                colorMatrix.setScale(0.9f, 0.8f, 0.6f, 1.0f);
                break;
            case COOL:
                colorMatrix.setScale(0.8f, 0.9f, 1.2f, 1.0f);
                break;
            case VIVID:
                colorMatrix.setSaturation(1.5f);
                break;
        }

        paint.setColorFilter(new ColorMatrixColorFilter(colorMatrix));
        canvas.drawBitmap(originalBitmap, 0, 0, paint);

        return result;
    }

    private Bitmap applyOverlay(Bitmap background, int frameResourceDrawable) {
        if (frameResourceDrawable == 0)
            return background;

        Bitmap finalResult = Bitmap.createBitmap(background.getWidth(), background.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(finalResult);

        canvas.drawBitmap(background, 0f, 0f, null);

        Bitmap overlayAsset = BitmapFactory.decodeResource(getResources(), frameResourceDrawable);

        Bitmap scaledOverlay = Bitmap.createScaledBitmap(overlayAsset, background.getWidth(), background.getHeight(), true);

        canvas.drawBitmap(scaledOverlay, 0f,0f,null);

        return finalResult;
    }

    private Bitmap applyLayout(Bitmap originalBitmap, LayoutType type){
        if (type == LayoutType.NONE || originalBitmap == null)
            return originalBitmap;

        View layoutView = null;
        switch (type) {
            case NEWSPAPER:
                layoutView = getLayoutInflater().inflate(R.layout.layout_template_newspaper, null);
                break;
            case MAGAZINE:
                layoutView = getLayoutInflater().inflate(R.layout.layout_template_magazine, null);
                break;
        }

        if (layoutView == null) {
            return originalBitmap;
        }

        ImageView templateImageView = layoutView.findViewById(R.id.resultImageView);
        if (templateImageView != null) {
            templateImageView.setImageBitmap(originalBitmap);

            // Blend Multiply
            Paint blendPaint = new Paint();
            blendPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.MULTIPLY));

            templateImageView.setLayerType(View.LAYER_TYPE_SOFTWARE, blendPaint);
        }

        layoutView.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        );

        int width = layoutView.getMeasuredWidth();
        int height = layoutView.getMeasuredHeight();

        if (width <= 0 || height <= 0) {
            width = originalBitmap.getWidth();
            height = originalBitmap.getHeight();
            layoutView.measure(
                    View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            );
        }

        layoutView.layout(0, 0, width, height);

        Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);

        layoutView.draw(canvas);

        return result;
    }

    private Bitmap generateFinalLayoutBitmap (List<Bitmap> photos, LayoutType type) {
        if (photos == null || photos.isEmpty())
            return null;

        LayoutSpec spec = getLayoutSpec(type);
        if (spec == null) {
            return photos.get(0);
        }

        View layoutView = LayoutInflater.from(this).inflate(spec.layoutResId, null);

        for (int i = 0; i < photos.size(); i++) {
            int slotNumber = i + 1;
            int slotId = getResources().getIdentifier("photo_slot_" + slotNumber, "id", getPackageName());
            ImageView slotView = layoutView.findViewById(slotId);

            if (slotView != null) {
                slotView.setImageBitmap(photos.get(i));

                // Blend Multiply for Magazine and NewsPaper
                if (type == LayoutType.NEWSPAPER || type == LayoutType.MAGAZINE) {
                    Paint blendPaint = new Paint();
                    blendPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.MULTIPLY));

                    slotView.setLayerType(View.LAYER_TYPE_SOFTWARE, blendPaint);
                }
            }
        }

        int width = spec.widthPx;
        int height = spec.heightPx;

        layoutView.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        );

        layoutView.layout(0, 0, width, height);
        Bitmap finalBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);

        Canvas canvas = new Canvas(finalBitmap);
        canvas.drawColor(android.graphics.Color.WHITE);
        layoutView.draw(canvas);

        return finalBitmap;
    }

    private LayoutSpec getLayoutSpec (LayoutType type) {
        switch (type) {
            case NONE:
            case NEWSPAPER:
                return new LayoutSpec(R.layout.layout_template_newspaper, 1200, 1800);
            case MAGAZINE:
                return new LayoutSpec(R.layout.layout_template_magazine, 1200, 1800);
            case LAYOUT_A:
                return new LayoutSpec(R.layout.layout_template_a, 600, 1800);
            case LAYOUT_B:
                return new LayoutSpec(R.layout.layout_template_b, 600, 1800);
            case LAYOUT_C:
                return new LayoutSpec(R.layout.layout_template_c, 600, 1800);
            case LAYOUT_D:
                return new LayoutSpec(R.layout.layout_template_d, 600, 1800);
            case LAYOUT_E:
                return new LayoutSpec(R.layout.layout_template_e, 600, 1800);
            case LAYOUT_F:
                return new LayoutSpec(R.layout.layout_template_f, 600, 1800);
            case LAYOUT_G:
                return new LayoutSpec(R.layout.layout_template_g, 600, 1800);
            /*case LAYOUT_H:
                return new LayoutSpec(R.layout.layout_template_h, 1800, 600);
            case LAYOUT_I:
                //return new LayoutSpec(R.layout.layout_template_i, 1800, 1200);
            case LAYOUT_J:
                //return new LayoutSpec(R.layout.layout_template_j, 1800, 1200);
            case LAYOUT_K:
                //return new LayoutSpec(R.layout.layout_template_k, 1800, 1200);
            case LAYOUT_L:
                //return new LayoutSpec(R.layout.layout_template_l, 1800, 1200);
            case LAYOUT_M:
                //return new LayoutSpec(R.layout.layout_template_m, 1800, 1200);
            case LAYOUT_N:
                //return new LayoutSpec(R.layout.layout_template_n, 1800, 1200);
            case LAYOUT_O:
                //return new LayoutSpec(R.layout.layout_template_o, 1200, 1800);*/
            default:
                return null;
        }
    }

    private void processCapturedPhoto() {
        List<Bitmap> sourcePhotos = isFaceSwapMode ? swappedPhotosList : capturedPhotosList;
        if (sourcePhotos.isEmpty()) return;

        List<Bitmap> filteredPhotos = new ArrayList<>();
        for (Bitmap photo : sourcePhotos) {
            if (photo != null) {
                filteredPhotos.add(applyColorFilter(photo, currentFilter));
            }
        }

        Bitmap layoutBitmap = generateFinalLayoutBitmap(filteredPhotos, currentLayout);
        if (layoutBitmap == null) return;

        // Show to the result image
        originResultBitmap = layoutBitmap;

        resultBitmap = layoutBitmap;
        resultImageView.setImageBitmap(resultBitmap);

        // Save the photo to Gallery
    }

    private void generateBoomerang(List<Bitmap> sourcePhotos) {
        if (sourcePhotos == null || sourcePhotos.size() < 2) {
            return;
        }

        runOnUiThread(() -> showOverlay("Generating Boomerang", "Rendering video MP4..."));

        executorService.execute(() -> {
            try {
                File cacheDir = new File(getCacheDir(), "boomerang_frames");
                if (!cacheDir.exists()) cacheDir.mkdirs();

                File[] oldFiles = cacheDir.listFiles();
                if (oldFiles != null) {
                    for (File f : oldFiles) f.delete();
                }

                List<Bitmap> boomerangPattern = new ArrayList<>();

                for (int i = 0; i < sourcePhotos.size(); i++) {
                    boomerangPattern.add(sourcePhotos.get(i));
                }

                for (int i = sourcePhotos.size() - 2; i > 0; i--) {
                    boomerangPattern.add(sourcePhotos.get(i));
                }

                List<Bitmap> finalSequence = new ArrayList<>();
                for (int loop = 0; loop < 3; loop++) {
                    finalSequence.addAll(boomerangPattern);
                }

                for (int i = 0; i < finalSequence.size(); i++) {
                    String fileName = String.format("frame_%03d.jpg", i + 1);
                    File file = new File(cacheDir, fileName);
                    FileOutputStream fos = new FileOutputStream(file);

                    // Compress to accelerate the render process
                    Bitmap frameBitmap = finalSequence.get(i);
                    if (frameBitmap.getWidth() > 1080 || frameBitmap.getHeight() > 1080) {
                        frameBitmap = ImageUtils.resizeImage(frameBitmap, 1080);
                    }

                    frameBitmap.compress(Bitmap.CompressFormat.JPEG, 85, fos);
                    fos.close();
                }

                String outFileName = "Boomerang_" + System.currentTimeMillis() + ".mp4";
                File outputDir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
                File outputFile = new File(outputDir, outFileName);

                String framesPattern = new File(cacheDir, "frame_%03d.jpg").getAbsolutePath();
                String command = String.format("-framerate 3 -i %s -vf \"scale=1080:-2\" -c:v libx264 -pix_fmt yuv420p -preset ultrafast %s",
                        framesPattern, outputFile.getAbsolutePath());

                FFmpegKit.executeAsync(command, session -> {
                    if (ReturnCode.isSuccess(session.getReturnCode())) {
                        runOnUiThread(() -> {
                            hideOverlay();
                            saveVideoToGallery(outputFile);

                            playBoomerangVideo(outputFile);
                        });
                    } else {
                        runOnUiThread(() -> {
                            hideOverlay();
                            Toast.makeText(MainActivity.this, "Failed generate Boomerang", Toast.LENGTH_SHORT).show();
                        });
                    }
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    hideOverlay();
                    showError("Error Boomerang: " + e.getMessage());
                });
            }
        });
    }

    private void playBoomerangVideo(File videoFile) {
        runOnUiThread(() -> {
            if (videoFile == null || !videoFile.exists()) return;

            //resultImageView.setVisibility(View.GONE);
            resultVideoView.setVisibility(View.VISIBLE);

            Uri videoUri = Uri.fromFile(videoFile);
            MediaItem mediaItem = MediaItem.fromUri(videoUri);

            resultPlayer.setMediaItem(mediaItem);
            resultPlayer.setRepeatMode(ExoPlayer.REPEAT_MODE_ONE); // Looping boomerang
            resultPlayer.prepare();
            resultPlayer.play();
        });
    }

    private void saveVideoToGallery(File videoFile) {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Video.Media.DISPLAY_NAME, videoFile.getName());
        values.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        values.put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES);

        Uri uri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
        if (uri != null) {
            try (java.io.OutputStream out = getContentResolver().openOutputStream(uri);
                 FileInputStream in = new FileInputStream(videoFile)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                Toast.makeText(this, "Boomerang (MP4) saved to Gallery!", Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private void saveResult() {
        if (resultBitmap == null) {
            Toast.makeText(this, "No result to save", Toast.LENGTH_SHORT).show();
            return;
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                permissionLauncher.launch(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE});
                return;
            }
        }

        executorService.execute(() -> {
            try {
                String fileName = "face_fusion_" + System.currentTimeMillis() + ".jpg";

                ContentValues values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES);

                Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (uri != null) {
                    OutputStream out = getContentResolver().openOutputStream(uri);
                    resultBitmap.compress(Bitmap.CompressFormat.JPEG, 95, out);
                    out.close();

                    runOnUiThread(() ->
                            Toast.makeText(this, "Image saved to Pictures folder", Toast.LENGTH_LONG).show()
                    );
                }
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> showError("Failed to save image: " + e.getMessage()));
            }
        });
    }

    private void shareResult() {
        if (resultBitmap == null) {
            Toast.makeText(this, "No result to share", Toast.LENGTH_SHORT).show();
            return;
        }

        executorService.execute(() -> {
            try {
                File shareDir = new File(getCacheDir(), "shared_images");
                if (!shareDir.exists()) shareDir.mkdirs();
                File shareFile = new File(shareDir, "face_fusion_share.jpg");

                FileOutputStream out = new FileOutputStream(shareFile);
                resultBitmap.compress(Bitmap.CompressFormat.JPEG, 95, out);
                out.close();

                Uri contentUri = FileProvider.getUriForFile(
                        this, getPackageName() + ".fileprovider", shareFile);

                runOnUiThread(() -> {
                    Intent shareIntent = new Intent(Intent.ACTION_SEND);
                    shareIntent.setType("image/jpeg");
                    shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
                    shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(shareIntent, "Share Face Fusion Result"));
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> showError("Failed to share image: " + e.getMessage()));
            }
        });
    }

    private void printResult() {
        if (resultBitmap == null) {
            Toast.makeText(this, "No result to print", Toast.LENGTH_SHORT).show();
            return;
        }

        btnPrintResult.setEnabled(false);
        Toast.makeText(this, "Sending to printer...", Toast.LENGTH_SHORT).show();

        printManager.print(this, resultBitmap, new PrintManager.Callback() {
            @Override
            public void onSuccess() {
                btnPrintResult.setEnabled(true);
                Toast.makeText(MainActivity.this, "Print job sent", Toast.LENGTH_LONG).show();
            }

            @Override
            public void onError(String message) {
                btnPrintResult.setEnabled(true);
                showError(message);
            }
        });
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);

        cameraProviderFuture.addListener(() ->{
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();

                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(viewFinder.getSurfaceProvider());

                imageCapture = new ImageCapture.Builder().build();

                CameraSelector cameraSelector;

                if (isFrontCamera) {
                    cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA;
                } else {
                    cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;
                }

                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageCapture);
            } catch (ExecutionException | InterruptedException e) {
                e.printStackTrace();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void stopCamera(){
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                cameraProviderFuture.get().unbindAll();
            } catch (ExecutionException | InterruptedException e) {
                e.printStackTrace();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void startTimerAndCapture() {
        btnCapture.setEnabled(false);
        tvCountdown.setVisibility(View.VISIBLE);

        new CountDownTimer(3000, 1000) {
            public void onTick(long millisUntilFinished) {
                tvCountdown.setText(String.valueOf(millisUntilFinished / 1000 + 1));
            }

            public void onFinish() {
                tvCountdown.setText("Hold...");
                takePhoto();
            }
        }.start();
    }

    private void takePhoto() {
        if (imageCapture == null) return;

        imageCapture.takePicture(ContextCompat.getMainExecutor(this), new ImageCapture.OnImageCapturedCallback() {
            @Override
            public void onCaptureSuccess(@NonNull ImageProxy image) {
                // Convert ImageProxy to Bitmap
                Bitmap bitmap = imageProxyToBitmap(image);
                image.close();

                // Bring back UI to original state
                tvCountdown.setVisibility(View.GONE);
                btnCapture.setEnabled(true);
                btnCapture.setText("Capture");

                if (currentReplaceIndex != -1) {
                    Bitmap oldPhoto = capturedPhotosList.set(currentReplaceIndex, bitmap);
                    targetTemplatesList.set(currentReplaceIndex, targetBitmap);
                    if (oldPhoto != null && !oldPhoto.isRecycled()) {
                        oldPhoto.recycle();
                    }

                    currentReplaceIndex = -1; // Reset retake mode
                } else {
                    if (capturedPhotosList.size() < maxPhotosRequired) {
                        capturedPhotosList.add(bitmap);
                        targetTemplatesList.add(targetBitmap);
                    }
                }

                setPreviewImage(bitmap);
                updateThumbnailUI();

                // Check if all photos already collected
                if (capturedPhotosList.size() == maxPhotosRequired && currentReplaceIndex == -1) {
                    btnCapture.setEnabled(false);

                    sourceBitmap = capturedPhotosList.get(0);

                    // Check the Face Swap Mode
                    if (isFaceSwapMode){
                        if (isOnlineMode){
                            // Online
                            processOnlineFaceSwap();
                        } else {
                            // Offline
                            //processFaceFusion();
                            processMultiFaceFusion();
                        }
                    }else {
                        // Bypass Face Swap
                        /*originResultBitmap = sourceBitmap;
                        resultBitmap = sourceBitmap;*/

                        Bitmap finalLayout = generateFinalLayoutBitmap(capturedPhotosList, currentLayout);

                        originResultBitmap = finalLayout;
                        resultBitmap = finalLayout;

                        runOnUiThread(() -> {
                            hideOverlay();
                            cameraCard.setVisibility(View.GONE);
                            multiPhotoTrackerLayout.setVisibility(View.GONE);

                            btnProcess.setEnabled(true);
                            btnProcess.setVisibility(View.GONE);
                            resultCard.setVisibility(View.VISIBLE);
                            btnReset.setVisibility(View.VISIBLE);

                            stopAnimationVideo();
                            animVideoContainer.setVisibility(View.GONE);

                            if (resultImageView != null && resultBitmap != null) {
                                resultImageView.setImageBitmap(resultBitmap);
                            }
                        });

                        if (originResultBitmap != null) {
                            processCapturedPhoto();
                        }

                        generateBoomerang(capturedPhotosList);
                    }
                } else {
                    /*if (currentReplaceIndex != -1) {
                        btnCapture.setText("Retake");
                    } else {
                        btnCapture.setText("Capture Next");
                    }*/
                    runOnUiThread(() -> {
                        if (isFaceSwapMode){
                            stopCamera();
                        }
                        cameraCard.setVisibility(isFaceSwapMode ? View.GONE : View.VISIBLE);
                        templateCard.setVisibility(isFaceSwapMode ? View.VISIBLE: View.GONE);
                    });
                }

                // Put the bitmap to Ai Model
                //sourceBitmap = bitmap;
            }

            @Override
            public void onError(@NonNull ImageCaptureException exception) {
                exception.printStackTrace();
                btnCapture.setEnabled(true);
                Toast.makeText(MainActivity.this, "Failed take the photo", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private Bitmap imageProxyToBitmap(ImageProxy image) {
        ByteBuffer buffer = image.getPlanes()[0].getBuffer();
        byte[] bytes = new byte[buffer.remaining()];
        buffer.get(bytes);
        //return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);

        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);

        int rotationDegrees = image.getImageInfo().getRotationDegrees();

        if (rotationDegrees != 0) {
            android.graphics.Matrix matrix = new android.graphics.Matrix();
            matrix.postRotate(rotationDegrees);

            Bitmap rotatedBitmap = Bitmap.createBitmap(
                    bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true
            );

            if (bitmap != rotatedBitmap) {
                bitmap.recycle();
            }
            return rotatedBitmap;
        }

        return bitmap;
    }

    private void updateThumbnailUI() {
        runOnUiThread(() -> {
            if (maxPhotosRequired <= 1) {
                multiPhotoTrackerLayout.setVisibility(View.GONE);
                return;
            }

            multiPhotoTrackerLayout.setVisibility(View.VISIBLE);

            // Update counter text
            tvPhotoCounter.setText("Photo " + capturedPhotosList.size() + " / " + maxPhotosRequired);

            // Clear the container
            capturedPhotosContainer.removeAllViews();

            // Render thumbnail for each taken photos
            for (int i = 0; i < capturedPhotosList.size(); i++){
                final int index = i;
                ImageView thumbView = new ImageView(MainActivity.this);

                int size = 120;
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
                params.setMargins(8, 0, 8, 0);
                thumbView.setLayoutParams(params);

                thumbView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumbView.setImageBitmap(capturedPhotosList.get(i));

                // Visual effect when selected to retake
                if (currentReplaceIndex == index) {
                    thumbView.setAlpha(0.5f);
                    thumbView.setBackgroundColor(Color.GREEN);
                    thumbView.setPadding(4, 4, 4, 4);
                } else {
                    thumbView.setAlpha(1.0f);
                    thumbView.setPadding(0, 0, 0, 0);
                }

                // Click the thumbnail to activate retake mode
                thumbView.setOnClickListener(v -> {
                    if (currentReplaceIndex == index) {
                        // Cancel retake if click the same thumbnail
                        currentReplaceIndex = -1;
                        setPreviewImage(null);
                        btnCapture.setText("Capture");
                    } else {
                        currentReplaceIndex = index;
                        //btnCapture.setText("Retake photo " + (index + 1));
                        setPreviewImage(capturedPhotosList.get(index));

                        stopCamera();
                        cameraCard.setVisibility(isFaceSwapMode ? View.GONE : View.VISIBLE);
                        templateCard.setVisibility(isFaceSwapMode ? View.VISIBLE : View.GONE);
                        Toast.makeText(MainActivity.this, "Select template to retake the photo " + (index + 1), Toast.LENGTH_LONG).show();
                    }
                    updateThumbnailUI();
                });

                capturedPhotosContainer.addView(thumbView);
            }

            // Add placeholder for remaining photos
            int remaining = maxPhotosRequired - capturedPhotosList.size();
            for (int i = 0; i < remaining; i++) {
                ImageView emptyView = new ImageView(MainActivity.this);
                int size = 120;
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
                params.setMargins(8, 0, 8, 0);
                emptyView.setLayoutParams(params);

                emptyView.setBackgroundColor(android.graphics.Color.LTGRAY); // Placeholder Color
                capturedPhotosContainer.addView(emptyView);
            }
        });
    }

    private void setPreviewImage(Bitmap bitmap) {
        currentPreviewBitmap = bitmap;
        runOnUiThread(() -> {
            if (bitmap != null) {
                previewCard.setVisibility(View.VISIBLE);
                previewCapturedImageView.setImageBitmap(bitmap);
            } else {
                previewCard.setVisibility(View.GONE);
            }
        });
    }

    private void takeSelfie() {
        File photoFile = null;
        try {
            photoFile = File.createTempFile("selfie_", ".jpg", getExternalFilesDir(Environment.DIRECTORY_PICTURES));
        } catch (IOException ex) {
            Log.e(TAG, "Failed create file for selfie", ex);
        }

        if (photoFile != null) {
            sourceImageUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", photoFile);
            takePictureLauncher.launch(sourceImageUri);
        }
    }

    private void onTemplateSelected(int drawableResId) {
        Bitmap templateBitmap = BitmapFactory.decodeResource(getResources(), drawableResId);

        if (templateBitmap.getConfig() != Bitmap.Config.ARGB_8888) {
            Bitmap converted = templateBitmap.copy(Bitmap.Config.ARGB_8888, false);
            templateBitmap.recycle();
            templateBitmap = converted;
        }

        if (templateBitmap.getWidth() > 1024 || templateBitmap.getHeight() > 1024) {
            templateBitmap = ImageUtils.resizeImage(templateBitmap, 1024);
        }

        targetBitmap = templateBitmap;
        targetImageView.setImageBitmap(templateBitmap);
        templateSelectedImage.setImageBitmap(templateBitmap);
        templateCard.setVisibility(View.GONE);
        cameraCard.setVisibility(View.VISIBLE);
        //btnProcess.setVisibility(View.VISIBLE);

        startCamera();

        detectTargetFacesAsync(templateBitmap);
    }

    private void showScreenSaver() {
        screenSaverContainer.setVisibility(View.VISIBLE);
        nestedScrollView.setVisibility(View.GONE);
        if (!screenSaverVideo.isPlaying()) {
            screenSaverVideo.start();
        }
    }

    private void hideScreenSaver() {
        if (screenSaverContainer.getVisibility() == View.VISIBLE) {
            screenSaverContainer.setVisibility(View.GONE);
            nestedScrollView.setVisibility(View.VISIBLE);
            if (screenSaverVideo.isPlaying()) {
                screenSaverVideo.pause();
            }
        }
    }

    private void startInactivityTimer() {
        inactivityHandler.removeCallbacks(inactivityRunnable);
        inactivityHandler.postDelayed(inactivityRunnable, INACTIVITY_TIMEOUT);
    }

    private void startAnimationVideo() {
        if (player != null) {
            player.seekTo(0);
            player.play();
        }
    }

    private void stopAnimationVideo() {
        if (player != null) {
            player.pause();
        }
    }

    private void requestPermissions() {
        List<String> permissionsNeeded = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.INTERNET)
                != PackageManager.PERMISSION_GRANTED) {
            permissionsNeeded.add(Manifest.permission.INTERNET);
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            permissionsNeeded.add(Manifest.permission.CAMERA);
        }

        if (!permissionsNeeded.isEmpty()) {
            permissionLauncher.launch(permissionsNeeded.toArray(new String[0]));
        } else {
            if (!isFaceSwapMode){
                startCamera();
            }
        }
    }

    private void showError(String message) {
        new AlertDialog.Builder(this)
                .setTitle("Error")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executorService.shutdown();
        cameraExecutor.shutdown();
        stopPolling();

        if (faceDetector != null) faceDetector.close();
        if (faceEmbedder != null) faceEmbedder.close();
        if (faceSwapper != null) faceSwapper.close();

        if (sourceBitmap != null) sourceBitmap.recycle();
        if (targetBitmap != null) targetBitmap.recycle();
        if (libraryTargetBitmap != null) libraryTargetBitmap.recycle();
        if (resultBitmap != null) resultBitmap.recycle();
        if (originResultBitmap != null) originResultBitmap.recycle();

        if (player != null) {
            player.release();
            player = null;
        }

        if (resultPlayer != null) {
            resultPlayer.release();
            resultPlayer = null;
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        // Always reset timer once the screen is touched
        if (ev.getAction() == MotionEvent.ACTION_DOWN) {
            startInactivityTimer();
        }

        // Logic if the screen saver is active
        if (screenSaverContainer.getVisibility() == View.VISIBLE) {
            if (ev.getAction() == MotionEvent.ACTION_DOWN) {
                hideScreenSaver();
            }
            return true;
        }
        return super.dispatchTouchEvent(ev);
    }
}