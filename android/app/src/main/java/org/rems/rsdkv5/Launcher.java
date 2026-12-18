
package org.rems.rsdkv5;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.io.File;

public class Launcher extends AppCompatActivity {

    public static Launcher instance;

    private static final String GAME_FOLDER =
            "/storage/emulated/0/download";

    private static File basePath;

    private boolean settingsOpened = false;
    private boolean gameStarted = false;

    public static File refreshStore() {
        if (basePath == null) {
            basePath = new File(GAME_FOLDER);
        }
        return basePath;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        instance = this;

        if (!new File(GAME_FOLDER).isDirectory()) {
            new AlertDialog.Builder(this)
                    .setTitle("Downloads folder not found")
                    .setMessage("Cannot find: " + GAME_FOLDER)
                    .setPositiveButton("OK",
                            (dialog, which) -> finish())
                    .setCancelable(false)
                    .show();
            return;
        }

        requestStorageAccess();
    }

    private void requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            if (!Environment.isExternalStorageManager()) {
                if (settingsOpened) {
                    Toast.makeText(this,
                            "Storage permission is required.",
                            Toast.LENGTH_LONG).show();
                    return;
                }

                settingsOpened = true;

                try {
                    Intent intent = new Intent(
                            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                } catch (Exception e) {
                    Intent intent = new Intent(
                            Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                    startActivity(intent);
                }
                return;
            }
        } else if (Build.VERSION.SDK_INT >= 23) {
            if (ContextCompat.checkSelfPermission(this,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{
                                Manifest.permission.READ_EXTERNAL_STORAGE,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE
                        }, 100);
                return;
            }
        }

        startGame();
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (!gameStarted && new File(GAME_FOLDER).isDirectory()) {
            if (Build.VERSION.SDK_INT < 30
                    || Environment.isExternalStorageManager()) {
                startGame();
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode,
                permissions, grantResults);

        if (requestCode == 100) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startGame();
            } else {
                Toast.makeText(this,
                        "Storage permission is required.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    private void startGame() {
        if (gameStarted) return;

        File folder = refreshStore();

        if (!new File(folder, "Settings.ini").isFile()) {
            new AlertDialog.Builder(this)
                    .setTitle("Game data not found")
                    .setMessage("The Downloads folder must contain "
                            + "compatible Sonic Mania game data, "
                            + "including Settings.ini.")
                    .setPositiveButton("OK",
                            (dialog, which) -> finish())
                    .setCancelable(false)
                    .show();
            return;
        }

        gameStarted = true;

        Intent intent = new Intent(this, RSDK.class);
        intent.putExtra("basePath", folder.getAbsolutePath());
        startActivity(intent);
    }
}
