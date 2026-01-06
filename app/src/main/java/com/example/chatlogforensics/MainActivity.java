package com.example.chatlogforensics;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;

public

class MainActivity extends AppCompatActivity {

    private Uri fileUri = null;

    Button btnUpload, btnExtract, btnForensics, btnFilter, btnLogout, btnExit;
    TextView tvResult;

    // Modern Activity Result API for file picking
    private final ActivityResultLauncher<Intent> filePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    fileUri = result.getData().getData();
                    tvResult.setText("File uploaded successfully!");
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Firebase Auth check
        FirebaseAuth mAuth = FirebaseAuth.getInstance();
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        btnUpload = findViewById(R.id.btnUpload);
        btnExtract = findViewById(R.id.btnExtract);
        btnForensics = findViewById(R.id.btnForensics);
        btnFilter = findViewById(R.id.btnFilter);
        btnLogout = findViewById(R.id.btnLogout);
        btnExit = findViewById(R.id.btnExit); // <-- Exit button
        tvResult = findViewById(R.id.tvResult);

        btnUpload.setOnClickListener(v -> pickHtmlFile());

        btnExtract.setOnClickListener(v -> {
            if (fileUri != null) {
                String content = readFileContent(fileUri);
                tvResult.setText(content.isEmpty() ? "File is empty or could not be read." : content);
            } else {
                tvResult.setText("Please upload a file first.");
            }
        });

        btnForensics.setOnClickListener(v -> {
            if (fileUri != null) {
                String content = readFileContent(fileUri);
                showForensics(fileUri, content);
            } else {
                tvResult.setText("Please upload a file first.");
            }
        });

        btnFilter.setOnClickListener(v -> {
            if (fileUri != null) {
                String content = readFileContent(fileUri);
                if (content.isEmpty()) {
                    tvResult.setText("File is empty or could not be read.");
                } else {
                    String cleanChat = extractCleanChatMessages(content);
                    tvResult.setText(cleanChat.isEmpty()
                            ? "No chat messages found or unable to parse file."
                            : cleanChat);
                }
            } else {
                tvResult.setText("Please upload a file first.");
            }
        });

        btnLogout.setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });

        btnExit.setOnClickListener(v -> {
            finishAffinity();  // Closes all activities and exits the app
            System.exit(0);    // Ensures the app process is killed
        });
    }

    private void pickHtmlFile() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        String[] mimeTypes = {"text/html", "text/plain"};
        intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        filePickerLauncher.launch(Intent.createChooser(intent, "Select HTML File"));
    }

    private String readFileContent(Uri uri) {
        if (uri == null) return "";
        StringBuilder builder = new StringBuilder();
        try (InputStream inputStream = getContentResolver().openInputStream(uri);
             BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line).append("\n");
            }
        } catch (Exception e) {
            return "";
        }
        return builder.toString();
    }

    private void showForensics(Uri uri, String content) {
        String displayName = "Unknown";
        long size = -1;

        // Try to get file info using ContentResolver
        try (android.database.Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                int sizeIndex = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE);
                if (nameIndex != -1) displayName = cursor.getString(nameIndex);
                if (sizeIndex != -1) size = cursor.getLong(sizeIndex);
            }
        } catch (Exception ignored) {}

        int lineCount = content.split("\n").length;

        StringBuilder info = new StringBuilder();
        info.append("File Name: ").append(displayName).append("\n");
        info.append("File Size: ").append(size >= 0 ? size + " bytes" : "Unknown").append("\n");
        info.append("Number of Lines: ").append(lineCount).append("\n");

        tvResult.setText(info.toString());
    }

    /**
     * Extracts and returns clean chat messages from Messenger Plus! HTML log.
     */
    private String extractCleanChatMessages(String htmlContent) {
        StringBuilder clean = new StringBuilder();
        try {
            Document doc = Jsoup.parse(htmlContent);
            // Select all rows in the chat table
            Elements rows = doc.select("div.mplsession table tr");
            for (Element row : rows) {
                Element th = row.selectFirst("th");
                Element td = row.selectFirst("td");
                if (th != null && td != null) {
                    // Extract time
                    Element timeSpan = th.selectFirst("span.time");
                    String time = timeSpan != null ? timeSpan.text() : "";
                    // Extract sender (text after </span> and before ':')
                    String thHtml = th.html();
                    String sender = "";
                    // Remove the <span>...</span> part
                    if (thHtml.contains("</span>")) {
                        String afterSpan = thHtml.substring(thHtml.indexOf("</span>") + 7).trim();
                        if (afterSpan.endsWith(":")) {
                            sender = afterSpan.substring(0, afterSpan.length() - 1).trim();
                        } else {
                            sender = afterSpan.trim();
                        }
                    }
                    // Extract message
                    String message = td.text();
                    // Build clean line
                    clean.append(time)
                            .append(sender.isEmpty() ? "" : " | " + sender)
                            .append(" : ")
                            .append(message)
                            .append("\n");
                }
            }
        } catch (Exception e) {
            return "";
        }
        return clean.toString().trim();
    }
}
