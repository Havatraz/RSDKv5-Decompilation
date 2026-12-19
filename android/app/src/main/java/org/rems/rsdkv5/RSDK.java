
package org.rems.rsdkv5;

import static android.os.Build.VERSION.SDK_INT;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import com.google.androidgamesdk.GameActivity;

import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import android.view.MotionEvent;
import android.view.KeyEvent;
import android.view.InputDevice;
import android.view.WindowManager;
import android.widget.FrameLayout;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

public class RSDK extends GameActivity {

    static {
        System.loadLibrary("c++_shared");
        System.loadLibrary("RetroEngine");
    }

    private static File basePath;
    private static File logFile;

    private LoadingIcon loadingIcon;

    private static final HashMap<String, RecursiveIterator> iterators =
            new HashMap<>();

    public int pixWidth;
    public int pixHeight;

    public void setPixSize(int width, int height) {
        pixWidth = width;
        pixHeight = height;
    }

    private void hideSystemUI() {
        if (SDK_INT >= Build.VERSION_CODES.P) {
            getWindow().getAttributes().layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }

        WindowInsetsControllerCompat controller =
                new WindowInsetsControllerCompat(
                        getWindow(), getWindow().getDecorView());

        controller.hide(WindowInsetsCompat.Type.systemBars());
        controller.hide(WindowInsetsCompat.Type.displayCutout());
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        String folder = getIntent().getStringExtra("basePath");

        if (folder != null) {
            basePath = new File(folder);
        } else {
            basePath = Launcher.refreshStore();
        }

        if (basePath == null || !basePath.isDirectory()) {
            Log.e("RSDKv5-J", "Game folder not found.");
            finish();
            super.onCreate(savedInstanceState);
            return;
        }

        logFile = new File(basePath, "log.txt");

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        hideSystemUI();

        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);

        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        try {
            File parent = logFile.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }

            if (!logFile.exists()) {
                logFile.createNewFile();
            }
        } catch (IOException e) {
            Log.e("RSDKv5-J", "Cannot create log file.", e);
        }

        loadingIcon = new LoadingIcon(this, this);

        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onCreateSurfaceView() {
        this.mSurfaceView =
                new GameActivity.InputEnabledSurfaceView(this);

        FrameLayout frameLayout = new FrameLayout(this);
        this.contentViewId = ViewCompat.generateViewId();
        frameLayout.setId(this.contentViewId);

        frameLayout.addView(this.mSurfaceView);
        frameLayout.addView(loadingIcon);

        setContentView(frameLayout);
        frameLayout.requestFocus();

        this.mSurfaceView.getHolder().addCallback(this);
        ViewCompat.setOnApplyWindowInsetsListener(
                this.mSurfaceView, this);
    }

    @Override
    protected void onDestroy() {
        iterators.clear();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        hideSystemUI();
        super.onResume();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        InputDevice device = InputDevice.getDevice(event.getDeviceId());

        String deviceName = device != null ? device.getName() : "Unknown";
        int vendorId = device != null ? device.getVendorId() : -1;
        int productId = device != null ? device.getProductId() : -1;

        String message =
                "GAMEPAD EVENT: action=" + event.getAction()
                + " keyCode=" + event.getKeyCode()
                + " keyName=" + KeyEvent.keyCodeToString(event.getKeyCode())
                + " scanCode=" + event.getScanCode()
                + " device=" + deviceName
                + " vendorID=" + vendorId
                + " productID=" + productId
                + "\n";

        writeLog(message.getBytes(StandardCharsets.UTF_8), Log.INFO);

        // Only remap the identified USB controller.
        if (vendorId == 2064 && productId == 1) {

            int scanCode = event.getScanCode();

            // Filter duplicate DPAD_CENTER events for mapped buttons.
            if (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER
                    && ((scanCode >= 288 && scanCode <= 291)
                    || scanCode == 296)) {
                return true;
            }

            int mappedKeyCode = event.getKeyCode();

            // Map face buttons and Start.
            switch (event.getKeyCode()) {
                case 188: // Button 1 - Top -> Y
                    mappedKeyCode = KeyEvent.KEYCODE_BUTTON_Y;
                    break;

                case 189: // Button 2 - Right -> B
                    mappedKeyCode = KeyEvent.KEYCODE_BUTTON_B;
                    break;

                case 190: // Button 3 - Bottom -> A
                    mappedKeyCode = KeyEvent.KEYCODE_BUTTON_A;
                    break;

                case 191: // Button 4 - Left -> X
                    mappedKeyCode = KeyEvent.KEYCODE_BUTTON_X;
                    break;

                case 196: // Button 9 -> Start
                    mappedKeyCode = KeyEvent.KEYCODE_BUTTON_START;
                    break;
            }

            if (mappedKeyCode != event.getKeyCode()) {
                KeyEvent mappedEvent = new KeyEvent(
                        event.getDownTime(),
                        event.getEventTime(),
                        event.getAction(),
                        mappedKeyCode,
                        event.getRepeatCount(),
                        event.getMetaState(),
                        event.getDeviceId(),
                        event.getScanCode(),
                        event.getFlags(),
                        event.getSource()
                );

                writeLog(
                        ("GAMEPAD REMAP: "
                                + KeyEvent.keyCodeToString(event.getKeyCode())
                                + " -> "
                                + KeyEvent.keyCodeToString(mappedKeyCode)
                                + "\n").getBytes(StandardCharsets.UTF_8),
                        Log.INFO
                );

                return super.dispatchKeyEvent(mappedEvent);
            }
        }

        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        final int pointerCount = event.getPointerCount();
        int action = event.getActionMasked();
        int i = -1;

        switch (action) {
            case MotionEvent.ACTION_MOVE:
                for (i = 0; i < pointerCount; i++) {
                    int finger = event.getPointerId(i);
                    float x = event.getX(i) / mSurfaceView.getWidth();
                    float y = event.getY(i) / mSurfaceView.getHeight();
                    nativeOnTouch(finger, action, x, y);
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_DOWN:
                i = 0;
                // Fall through.

            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_POINTER_DOWN:
                if (i == -1) {
                    i = event.getActionIndex();
                }

                int finger = event.getPointerId(i);
                float x = event.getX(i) / mSurfaceView.getWidth();
                float y = event.getY(i) / mSurfaceView.getHeight();

                nativeOnTouch(finger, action, x, y);
                break;

            case MotionEvent.ACTION_CANCEL:
                for (i = 0; i < pointerCount; i++) {
                    int id = event.getPointerId(i);
                    float cx = event.getX(i) / mSurfaceView.getWidth();
                    float cy = event.getY(i) / mSurfaceView.getHeight();
                    nativeOnTouch(id, MotionEvent.ACTION_UP, cx, cy);
                }
                break;
        }

        return true;
    }

    public void setLoadingIcon(byte[] waitSpinner) throws IOException {
        loadingIcon.loadAnimationFiles(waitSpinner);
    }

    public static native byte[] nativeLoadFile(String file);

    public static native void nativeOnTouch(
            int fingerID, int action, float x, float y);

    /*
     * Resolve a game-relative path safely inside the game folder.
     */
    private static File resolveFile(byte[] path) {
        try {
            String relative = new String(path, StandardCharsets.UTF_8);

            File root = basePath.getCanonicalFile();
            File target = new File(root, relative).getCanonicalFile();

            if (!target.equals(root)
                    && !target.getPath().startsWith(
                            root.getPath() + File.separator)) {
                throw new SecurityException(
                        "Path outside game folder: " + relative);
            }

            return target;

        } catch (IOException e) {
            throw new IllegalArgumentException(
                    "Invalid game path", e);
        }
    }

    public int getFD(byte[] file, byte mode) {
        try {
            File target = resolveFile(file);

            if (mode != 'r') {
                File parent = target.getParentFile();

                if (parent != null) {
                    parent.mkdirs();
                }
            }

            int flags;

            switch (mode) {
                case 'r':
                    flags = ParcelFileDescriptor.MODE_READ_ONLY;
                    break;

                case 'a':
                    flags = ParcelFileDescriptor.MODE_WRITE_ONLY
                            | ParcelFileDescriptor.MODE_CREATE
                            | ParcelFileDescriptor.MODE_APPEND;
                    break;

                default:
                    flags = ParcelFileDescriptor.MODE_WRITE_ONLY
                            | ParcelFileDescriptor.MODE_CREATE
                            | ParcelFileDescriptor.MODE_TRUNCATE;
                    break;
            }

            ParcelFileDescriptor descriptor =
                    ParcelFileDescriptor.open(target, flags);

            return descriptor.detachFd();

        } catch (Exception e) {
            Log.e("RSDKv5-J",
                    "Cannot open file: "
                            + new String(file, StandardCharsets.UTF_8),
                    e);
            return 0;
        }
    }

    public void writeLog(byte[] array, int priority) {
        String message = new String(array, StandardCharsets.UTF_8);
        Log.println(priority, "RSDKv5", message);

        try (FileOutputStream output =
                     new FileOutputStream(logFile, true)) {
            output.write(array);
            output.flush();

        } catch (Exception e) {
            Log.e("RSDKv5-J", "Cannot write log.", e);
        }
    }

    public boolean fsExists(byte[] path) {
        return resolveFile(path).exists();
    }

    public boolean fsIsDir(byte[] path) {
        return resolveFile(path).isDirectory();
    }

    public String[] fsDirIter(byte[] path) {
        File directory = resolveFile(path);

        if (!directory.isDirectory()) {
            return new String[0];
        }

        List<String> output = new ArrayList<>();
        File[] files = directory.listFiles();

        if (files != null) {
            String relative = new String(path, StandardCharsets.UTF_8);

            for (File file : files) {
                if (file.isDirectory()) {
                    output.add(relative.isEmpty()
                            ? file.getName()
                            : relative + "/" + file.getName());
                }
            }
        }

        return output.toArray(new String[0]);
    }

    private static class RecursiveIterator {
        private final ArrayDeque<File> pending = new ArrayDeque<>();

        RecursiveIterator(File root) {
            File[] children = root.listFiles();

            if (children != null) {
                for (File child : children) {
                    pending.addLast(child);
                }
            }
        }

        String next() {
            while (!pending.isEmpty()) {
                File file = pending.removeFirst();

                if (file.isDirectory()) {
                    File[] children = file.listFiles();

                    if (children != null) {
                        for (File child : children) {
                            pending.addLast(child);
                        }
                    }

                } else {
                    String root = basePath.getAbsolutePath();
                    String full = file.getAbsolutePath();

                    if (full.startsWith(root + File.separator)) {
                        return full.substring(root.length() + 1);
                    }
                }
            }

            return null;
        }
    }

    public String fsRecurseIter(byte[] path) {
        String relative = new String(path, StandardCharsets.UTF_8);

        RecursiveIterator iterator = iterators.get(relative);

        if (iterator == null) {
            File directory = resolveFile(path);

            if (!directory.isDirectory()) {
                return null;
            }

            iterator = new RecursiveIterator(directory);
            iterators.put(relative, iterator);
        }

        String result = iterator.next();

        if (result == null) {
            iterators.remove(relative);
        }

        return result;
    }

    public void showLoadingIcon() {
        loadingIcon.show();
    }

    public void hideLoadingIcon() {
        loadingIcon.hide();
    }
}
