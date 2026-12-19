
package org.rems.rsdkv5;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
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

        showStartupScreen();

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

    private void showStartupScreen() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(32, 32, 32, 32);

        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{
                        Color.rgb(5, 15, 45),
                        Color.rgb(0, 0, 0)
                });

        layout.setBackground(background);

        // SONIC MANIA colored title
        TextView title = new TextView(this);

        String titleText = "SONIC MANIA";
        SpannableString coloredTitle =
                new SpannableString(titleText);

        int[] colors = {
                Color.rgb(41, 169, 255),  // S - Blue
                Color.rgb(255, 212, 59),  // O - Yellow
                Color.rgb(255, 69, 69),   // N - Red
                Color.rgb(66, 214, 107),  // I - Green
                Color.rgb(182, 107, 255)  // C - Purple
        };

        for (int i = 0; i < 5; i++) {
            coloredTitle.setSpan(
                    new ForegroundColorSpan(colors[i]),
                    i,
                    i + 1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            );
        }

        // MANIA - Light blue
        coloredTitle.setSpan(
                new ForegroundColorSpan(
                        Color.rgb(41, 169, 255)),
                6,
                11,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        );

        title.setText(coloredTitle);
        title.setTextSize(36);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        layout.addView(title);

        // Creator credit
        TextView credit = new TextView(this);
        credit.setText("by HEMILA ADAM");
        credit.setTextColor(Color.WHITE);
        credit.setTextSize(18);
        credit.setGravity(Gravity.CENTER);
        credit.setPadding(0, 8, 0, 28);
        layout.addView(credit);

        // Gamepad mapping title
        TextView mappingTitle = new TextView(this);
        mappingTitle.setText("GAMEPAD MAPPING");
        mappingTitle.setTextColor(Color.rgb(255, 210, 50));
        mappingTitle.setTextSize(20);
        mappingTitle.setTypeface(
                Typeface.DEFAULT, Typeface.BOLD);
        mappingTitle.setGravity(Gravity.CENTER);
        mappingTitle.setPadding(0, 8, 0, 16);
        layout.addView(mappingTitle);

        // Controller buttons
        addMappingLine(layout, "BUTTON 1     A / J");
        addMappingLine(layout, "BUTTON 2     S / K");
        addMappingLine(layout, "BUTTON 3     W / U");
        addMappingLine(layout, "BUTTON 4     Q / I");
        addMappingLine(layout, "START             ENTER");
        addMappingLine(layout,
                "D-PAD             UP / DOWN / LEFT / RIGHT");

        // Loading message
        TextView loading = new TextView(this);
        loading.setText("Starting game...");
        loading.setTextColor(Color.LTGRAY);
        loading.setTextSize(14);
        loading.setGravity(Gravity.CENTER);
        loading.setPadding(0, 28, 0, 0);
        layout.addView(loading);

        setContentView(layout);
    }

    private void addMappingLine(
            LinearLayout layout, String text) {

        TextView line = new TextView(this);
        line.setText(text);
        line.setTextColor(Color.WHITE);
        line.setTextSize(16);
        line.setGravity(Gravity.CENTER);
        line.setPadding(0, 5, 0, 5);

        layout.addView(line);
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

            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {

                ActivityCompat.requestPermissions(
                        this,
                        new String[]{
                                Manifest.permission.READ_EXTERNAL_STORAGE,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE
                        },
                        100);

                return;
            }
        }

        startGame();
    }

    @Override
    protected void onResume() {
        super.onResume();

        // Android 11 and newer: check permission after returning
        // from the all-files-access settings screen.
        // Android 7 to 10 launch after the permission callback.
        if (!gameStarted
                && Build.VERSION.SDK_INT >= 30
                && settingsOpened
                && Environment.isExternalStorageManager()) {

            startGame();
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults) {

        super.onRequestPermissionsResult(
                requestCode, permissions, grantResults);

        if (requestCode == 100) {

            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    == PackageManager.PERMISSION_GRANTED) {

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
        File gameData = new File(folder, "Data.rsdk");

        if (!gameData.isFile()) {

            new AlertDialog.Builder(this)
                    .setTitle("Game data not found")
                    .setMessage("Data.rsdk was not found in:\n"
                            + folder.getAbsolutePath())
                    .setPositiveButton("OK",
                            (dialog, which) -> finish())
                    .setCancelable(false)
                    .show();

            return;
        }

        gameStarted = true;

        Intent intent = new Intent(this, RSDK.class);
        intent.putExtra(
                "basePath",
                folder.getAbsolutePath());

        startActivity(intent);
    }
}
