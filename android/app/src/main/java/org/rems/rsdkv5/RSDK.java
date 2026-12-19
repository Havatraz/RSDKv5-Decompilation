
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

    /*
     * Dispatch a copy of the original event with a different key code.
     * The original action and timing are preserved, including key-up.
     */
    private boolean dispatchMappedKeyEvent(KeyEvent original, int keyCode) {
        return dispatchMappedKeyEvent(
                original, keyCode, original.getSource());
    }

    /*
     * Dispatch a mapped event using a specified input source.
     */
    private boolean dispatchMappedKeyEvent(
            KeyEvent original, int keyCode, int source) {

        KeyEvent mappedEvent = new KeyEvent(
                original.getDownTime(),
                original.getEventTime(),
                original.getAction(),
                keyCode,
                original.getRepeatCount(),
                original.getMetaState(),
                original.getDeviceId(),
                original.getScanCode(),
                original.getFlags(),
                source
        );

        writeLog(
                ("GAMEPAD REMAP: "
                        + KeyEvent.keyCodeToString(original.getKeyCode())
                        + " -> "
                        + KeyEvent.keyCodeToString(keyCode)
                        + " action=" + original.getAction()
                        + " source=0x" + Integer.toHexString(source)
                        + "\n").getBytes(StandardCharsets.UTF_8),
                Log.INFO
        );

        return super.dispatchKeyEvent(mappedEvent);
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
            int keyCode = event.getKeyCode();

            // Filter duplicate DPAD_CENTER events for mapped buttons.
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                    && ((scanCode >= 288 && scanCode <= 291)
                    || scanCode == 296
                    || scanCode == 297)) {
                return true;
            }

            int firstKey = -1;
            int secondKey = -1;

            switch (keyCode) {

                // Button 1: A + J
                case 188:
                    firstKey = KeyEvent.KEYCODE_A;
                    secondKey = KeyEvent.KEYCODE_J;
                    break;

                // Button 2: S + K
                case 189:
                    firstKey = KeyEvent.KEYCODE_S;
                    secondKey = KeyEvent.KEYCODE_K;
                    break;

                // Button 3: W + U
                case 190:
                    firstKey = KeyEvent.KEYCODE_W;
                    secondKey = KeyEvent.KEYCODE_U;
                    break;

                // Button 4: Q + I
                case 191:
                    firstKey = KeyEvent.KEYCODE_Q;
                    secondKey = KeyEvent.KEYCODE_I;
                    break;

                // D-pad Up: original Up + keyboard Up + Numpad 8
                case KeyEvent.KEYCODE_DPAD_UP:
                    firstKey = KeyEvent.KEYCODE_DPAD_UP;
                    secondKey = KeyEvent.KEYCODE_NUMPAD_8;
                    break;

                // D-pad Down: original Down + keyboard Down + Numpad 5
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    firstKey = KeyEvent.KEYCODE_DPAD_DOWN;
                    secondKey = KeyEvent.KEYCODE_NUMPAD_5;
                    break;

                // D-pad Left: original Left + keyboard Left + Numpad 4
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    firstKey = KeyEvent.KEYCODE_DPAD_LEFT;
                    secondKey = KeyEvent.KEYCODE_NUMPAD_4;
                    break;

                // D-pad Right: original Right + keyboard Right + Numpad 6
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    firstKey = KeyEvent.KEYCODE_DPAD_RIGHT;
                    secondKey = KeyEvent.KEYCODE_NUMPAD_6;
                    break;

                // Physical Start -> Enter (restored working mapping)
                case 196:
                    firstKey = KeyEvent.KEYCODE_ENTER;
                    break;
            }

            if (firstKey != -1) {

                // D-pad: preserve the original controller event,
                // then send both mappings as keyboard events.
                if (keyCode == KeyEvent.KEYCODE_DPAD_UP
                        || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                        || keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                        || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {

                    boolean controllerHandled =
                            super.dispatchKeyEvent(event);

                    boolean keyboardHandled =
                            dispatchMappedKeyEvent(
                                    event,
                                    firstKey,
                                    InputDevice.SOURCE_KEYBOARD);

                    boolean secondHandled = false;

                    if (secondKey != -1) {
                        secondHandled = dispatchMappedKeyEvent(
                                event,
                                secondKey,
                                InputDevice.SOURCE_KEYBOARD);
                    }

                    return controllerHandled
                            || keyboardHandled
                            || secondHandled;
                }

                // Face buttons and Start keep their existing event source.
                boolean firstHandled =
                        dispatchMappedKeyEvent(event, firstKey);

                if (secondKey != -1) {
                    boolean secondHandled =
                            dispatchMappedKeyEvent(event, secondKey);

                    return firstHandled || secondHandled;
                }

                return firstHandled;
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
