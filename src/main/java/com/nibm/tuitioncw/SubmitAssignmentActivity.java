package com.nibm.tuitioncw;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import java.util.HashMap;
import java.util.Map;

public class SubmitAssignmentActivity extends AppCompatActivity {

    private static final int PICK_FILE_REQUEST = 1;
    private static final int STORAGE_PERMISSION_REQUEST = 2;

    private Uri fileUri;
    private StorageReference storageRef;
    private DatabaseReference databaseRef;

    EditText etTitle;
    TextView tvFileName;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);// Use the correct layout!

        etTitle = findViewById(R.id.etAssignmentTitle);
        tvFileName = findViewById(R.id.tvFileName);
        Button btnChooseFile = findViewById(R.id.btnChooseFile); // Button is initialized here
        Button btnUpload = findViewById(R.id.btnUpload);

        storageRef = FirebaseStorage.getInstance().getReference("assignments");
        databaseRef = FirebaseDatabase.getInstance().getReference("assignment_submissions");

        btnChooseFile.setOnClickListener(v -> {
            //Toast.makeText(this, "Choose File clicked!", Toast.LENGTH_SHORT).show(); // DEBUG
            if (checkStoragePermission()) {
                openFileChooser();
            } else {
                requestStoragePermission();
            }
        });

        btnUpload.setOnClickListener(v -> uploadFile());
    }

    //Permission Check
    private boolean checkStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return true; // No explicit permission needed for system picker
        } else {
            return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                    == PackageManager.PERMISSION_GRANTED;
        }
    }

    //Request Permission if needed
    private void requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            openFileChooser(); // Directly open
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},
                    STORAGE_PERMISSION_REQUEST);
        }
    }

    //Handle permission result
    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == STORAGE_PERMISSION_REQUEST) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openFileChooser();
            } else {
                Toast.makeText(this, "Storage permission is required to select files", Toast.LENGTH_LONG).show();
            }
        }
    }

    //File Picker
    private void openFileChooser() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, PICK_FILE_REQUEST);
    }

    //Handle File Pick Result
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == PICK_FILE_REQUEST && resultCode == RESULT_OK && data != null && data.getData() != null) {
            fileUri = data.getData();
            tvFileName.setText(getFileName(fileUri));
        }
    }

    //Get File Name from URI
    private String getFileName(Uri uri) {
        String result = null;
        if (uri.getScheme().equals("content")) {
            try (android.database.Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if (index >= 0) result = cursor.getString(index);
                }
            }
        }
        if (result == null) {
            result = uri.getPath();
            int cut = result.lastIndexOf('/');
            if (cut != -1) result = result.substring(cut + 1);
        }
        return result;
    }

    //Upload file to Firebase
    private void uploadFile() {
        String title = etTitle.getText().toString().trim();

        if (fileUri != null && !title.isEmpty()) {
            String fileName = System.currentTimeMillis() + "_" + title;
            StorageReference fileRef = storageRef.child(fileName);

            fileRef.putFile(fileUri)
                    .continueWithTask(task -> {
                        if (!task.isSuccessful()) {
                            throw task.getException();
                        }
                        return fileRef.getDownloadUrl();
                    })
                    .addOnCompleteListener(task -> {
                        if (task.isSuccessful()) {
                            Uri downloadUri = task.getResult();
                            String uploadId = databaseRef.push().getKey();

                            Map<String, String> data = new HashMap<>();
                            data.put("title", title);
                            data.put("fileUrl", downloadUri.toString());
                            data.put("studentId", FirebaseAuth.getInstance().getCurrentUser().getUid());

                            databaseRef.child(uploadId).setValue(data);
                            Toast.makeText(this, "Uploaded successfully", Toast.LENGTH_SHORT).show();

                            // Reset form
                            etTitle.setText("");
                            tvFileName.setText("No file selected");
                            fileUri = null;
                        } else {
                            Toast.makeText(this, "Upload failed: " + task.getException().getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
        } else {
            Toast.makeText(this, "Please fill all fields and select a file", Toast.LENGTH_SHORT).show();
        }
    }
}
