package com.example.smartforma;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.http.*;

public class MainActivity extends AppCompatActivity {

    // --- UI элементы ---
    private ImageView imageView;
    private Button btnCamera, btnAI, btnShareResult, btnSaveWorkout, btnCalculateBMI;
    private TextView tvRecommendation, tvBMI, tvWorkoutPlan;
    private EditText etHeight, etWeight, etExerciseName, etRepetitions, etDuration;
    private RecyclerView rvWorkoutResults;
    private ProgressBar progressBar;
    private LinearLayout workoutInputPanel;

    // --- Данные пользователя ---
    private String currentBMI = null;
    private Uri currentPhotoUri;
    private String currentUserId = "user_123";

    // --- Конфигурация бэкенда ---
    private static final String BASE_URL = "http://172.20.10.2:5000/api/";
    private ApiService apiService;

    // --- Конфигурация OpenRouter ---
    private static final String OPENROUTER_API_KEY = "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";
    private static final String OPENROUTER_URL = "https://openrouter.ai/api/v1/chat/completions";
    private static final String[] FALLBACK_MODELS = {
            "qwen/qwen3.6-plus:free",
            "allenai/molmo-7b-d:free",
            "microsoft/phi-3.5-vision-instruct:free",
            "openrouter/free"
    };

    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build();

    // --- Launcher для камеры и галереи ---
    private final ActivityResultLauncher<Uri> cameraLauncher = registerForActivityResult(
            new ActivityResultContracts.TakePicture(), success -> {
                if (success && currentPhotoUri != null) {
                    imageView.setImageURI(currentPhotoUri);
                }
            });

    private final ActivityResultLauncher<String> galleryLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    imageView.setImageURI(uri);
                    currentPhotoUri = uri;
                }
            });

    // --- API Interface для Retrofit ---
    public interface ApiService {
        @POST("workout_results")
        Call<WorkoutResult> saveWorkoutResult(@Body WorkoutResult result);

        @GET("workout_results/{user_id}")
        Call<List<WorkoutResult>> getUserWorkoutResults(@Path("user_id") String userId);

        @POST("workout_plans")
        Call<WorkoutPlan> saveWorkoutPlan(@Body WorkoutPlan plan);

        @GET("workout_plans/{user_id}/{date}")
        Call<WorkoutPlan> getWorkoutPlanByDate(@Path("user_id") String userId, @Path("date") String date);

        @GET("workout_plans/{user_id}")
        Call<List<WorkoutPlan>> getAllUserWorkoutPlans(@Path("user_id") String userId);
    }

    // --- Модели данных ---
    public static class WorkoutResult {
        public String id;
        public String userId;
        public String date;
        public String exerciseName;
        public int repetitions;
        public int duration;
        public int caloriesBurned;

        public WorkoutResult() {}

        public WorkoutResult(String userId, String date, String exerciseName,
                             int repetitions, int duration, int caloriesBurned) {
            this.userId = userId;
            this.date = date;
            this.exerciseName = exerciseName;
            this.repetitions = repetitions;
            this.duration = duration;
            this.caloriesBurned = caloriesBurned;
        }
    }

    public static class WorkoutPlan {
        public String id;
        public String userId;
        public String date;
        public String workoutName;
        public String exercises;
        public int duration;
        public int difficulty;

        public WorkoutPlan() {}
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initViews();
        initRetrofit();
        setupButtons();
        loadWorkoutResults();
        loadLocalHistory(); // Загружаем локальную историю при запуске
    }

    private void initViews() {
        imageView = findViewById(R.id.imageView);
        btnCamera = findViewById(R.id.btnCamera);
        btnAI = findViewById(R.id.btnAI);
        btnShareResult = findViewById(R.id.btnShareResult);
        btnSaveWorkout = findViewById(R.id.btnSaveWorkout);
        btnCalculateBMI = findViewById(R.id.btnCalculateBMI);
        tvRecommendation = findViewById(R.id.tvRecommendation);
        tvBMI = findViewById(R.id.tvBMI);
        tvWorkoutPlan = findViewById(R.id.tvWorkoutPlan);
        etHeight = findViewById(R.id.etHeight);
        etWeight = findViewById(R.id.etWeight);
        etExerciseName = findViewById(R.id.etExerciseName);
        etRepetitions = findViewById(R.id.etRepetitions);
        etDuration = findViewById(R.id.etDuration);
        rvWorkoutResults = findViewById(R.id.rvWorkoutResults);
        progressBar = findViewById(R.id.progressBar);
        workoutInputPanel = findViewById(R.id.workoutInputPanel);

        rvWorkoutResults.setLayoutManager(new LinearLayoutManager(this));
    }

    private void initRetrofit() {
        String baseUrl = "http://10.0.2.2:5000/api/";

        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build();

        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build();

        apiService = retrofit.create(ApiService.class);

        Log.d("RETROFIT", "Base URL: " + baseUrl);
    }

    private void setupButtons() {
        btnCamera.setOnClickListener(v -> showChoiceDialog());
        btnCalculateBMI.setOnClickListener(v -> calculateBMI());

        btnAI.setOnClickListener(v -> {
            if (currentPhotoUri == null) {
                Toast.makeText(this, "Сначала сделай или выбери фото!", Toast.LENGTH_LONG).show();
                return;
            }
            getAIRecommendation();
        });

        btnSaveWorkout.setOnClickListener(v -> saveCurrentWorkout());
        btnShareResult.setOnClickListener(v -> shareWorkoutResult());
    }

    private void calculateBMI() {
        String heightStr = etHeight.getText().toString().trim();
        String weightStr = etWeight.getText().toString().trim();
        if (heightStr.isEmpty() || weightStr.isEmpty()) {
            Toast.makeText(this, "Введите рост и вес", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            float heightCm = Float.parseFloat(heightStr);
            float weightKg = Float.parseFloat(weightStr);
            if (heightCm <= 0 || weightKg <= 0) {
                Toast.makeText(this, "Рост и вес должны быть больше нуля", Toast.LENGTH_SHORT).show();
                return;
            }
            float heightM = heightCm / 100f;
            float bmi = weightKg / (heightM * heightM);
            currentBMI = String.format("%.1f", bmi);
            tvBMI.setText("ИМТ: " + currentBMI);
            Toast.makeText(this, "ИМТ рассчитан: " + currentBMI, Toast.LENGTH_SHORT).show();
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Введите корректные числа", Toast.LENGTH_SHORT).show();
        }
    }

    // ==================== РАБОТА С БАЗОЙ ДАННЫХ ====================

    private void saveCurrentWorkout() {
        String exerciseName = etExerciseName.getText().toString().trim();
        String repetitionsStr = etRepetitions.getText().toString().trim();
        String durationStr = etDuration.getText().toString().trim();

        if (exerciseName.isEmpty() || repetitionsStr.isEmpty() || durationStr.isEmpty()) {
            Toast.makeText(this, "Заполните все поля тренировки", Toast.LENGTH_SHORT).show();
            return;
        }

        int repetitions = Integer.parseInt(repetitionsStr);
        int duration = Integer.parseInt(durationStr);
        int caloriesBurned = (int)(duration * 8.5f);

        String currentDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());

        WorkoutResult result = new WorkoutResult(currentUserId, currentDate, exerciseName,
                repetitions, duration, caloriesBurned);

        progressBar.setVisibility(View.VISIBLE);

        Call<WorkoutResult> call = apiService.saveWorkoutResult(result);
        call.enqueue(new Callback<WorkoutResult>() {
            @Override
            public void onResponse(Call<WorkoutResult> call, retrofit2.Response<WorkoutResult> response) {
                progressBar.setVisibility(View.GONE);
                if (response.isSuccessful()) {
                    Toast.makeText(MainActivity.this, "Тренировка сохранена на сервере! 🔥", Toast.LENGTH_SHORT).show();
                    etExerciseName.setText("");
                    etRepetitions.setText("");
                    etDuration.setText("");
                    loadWorkoutResults();
                } else {
                    // Сервер вернул ошибку — сохраняем локально
                    saveWorkoutLocally(exerciseName, repetitionsStr, durationStr);
                }
            }

            @Override
            public void onFailure(Call<WorkoutResult> call, Throwable t) {
                progressBar.setVisibility(View.GONE);
                // Сервер недоступен — сохраняем локально
                saveWorkoutLocally(exerciseName, repetitionsStr, durationStr);
                Log.e("API", "saveWorkoutResult error", t);
            }
        });
    }

    // НОВЫЙ МЕТОД — сохраняет тренировку локально (без сервера)
    private void saveWorkoutLocally(String exerciseName, String repetitionsStr, String durationStr) {
        String currentDateTime = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(new Date());
        String historyEntry = "📅 " + currentDateTime + " | " + exerciseName + " | " + repetitionsStr + " раз | " + durationStr + " мин";

        // Получаем старую историю из SharedPreferences
        SharedPreferences prefs = getSharedPreferences("SmartForma", MODE_PRIVATE);
        String oldHistory = prefs.getString("local_history", "");
        String newHistory = historyEntry + "\n" + oldHistory;

        // Сохраняем
        prefs.edit().putString("local_history", newHistory).apply();

        // Обновляем экран
        updateLocalHistoryDisplay();

        Toast.makeText(this, "✅ Тренировка сохранена ЛОКАЛЬНО", Toast.LENGTH_LONG).show();

        etExerciseName.setText("");
        etRepetitions.setText("");
        etDuration.setText("");
    }

    private void loadLocalHistory() {
        updateLocalHistoryDisplay();
    }

    private void updateLocalHistoryDisplay() {
        SharedPreferences prefs = getSharedPreferences("SmartForma", MODE_PRIVATE);
        String history = prefs.getString("local_history", "");

        if (history.isEmpty()) {
            tvWorkoutPlan.setText("📊 История тренировок:\n(пока пусто)");
        } else {
            tvWorkoutPlan.setText("📊 История тренировок (локально):\n\n" + history);
        }
    }

    private void loadWorkoutResults() {
        Call<List<WorkoutResult>> call = apiService.getUserWorkoutResults(currentUserId);
        call.enqueue(new Callback<List<WorkoutResult>>() {
            @Override
            public void onResponse(Call<List<WorkoutResult>> call, retrofit2.Response<List<WorkoutResult>> response) {
                if (response.isSuccessful() && response.body() != null && !response.body().isEmpty()) {
                    // Если сервер вернул данные — показываем их
                    updateWorkoutHistoryUI(response.body());
                } else {
                    // Если сервер пустой — показываем локальную историю
                    updateLocalHistoryDisplay();
                }
            }

            @Override
            public void onFailure(Call<List<WorkoutResult>> call, Throwable t) {
                // Сервер недоступен — показываем локальную историю
                updateLocalHistoryDisplay();
                Log.e("API", "loadWorkoutResults error", t);
            }
        });
    }

    private void loadWorkoutPlanForDate(String date) {
        Call<WorkoutPlan> call = apiService.getWorkoutPlanByDate(currentUserId, date);
        call.enqueue(new Callback<WorkoutPlan>() {
            @Override
            public void onResponse(Call<WorkoutPlan> call, retrofit2.Response<WorkoutPlan> response) {
                if (response.isSuccessful() && response.body() != null) {
                    displayWorkoutPlan(response.body());
                } else {
                    tvWorkoutPlan.setText("На эту дату нет запланированных тренировок");
                }
            }

            @Override
            public void onFailure(Call<WorkoutPlan> call, Throwable t) {
                tvWorkoutPlan.setText("Не удалось загрузить план тренировок");
            }
        });
    }

    private void displayWorkoutPlan(WorkoutPlan plan) {
        String display = "🏋️‍♂️ План на сегодня: " + plan.workoutName + "\n" +
                "⏱️ Длительность: " + plan.duration + " мин\n" +
                "📋 Упражнения: " + plan.exercises;
        tvWorkoutPlan.setText(display);
    }

    private void updateWorkoutHistoryUI(List<WorkoutResult> results) {
        StringBuilder history = new StringBuilder("📊 История тренировок (сервер):\n\n");
        for (WorkoutResult r : results) {
            history.append("📅 ").append(r.date)
                    .append(" - ").append(r.exerciseName)
                    .append(": ").append(r.repetitions).append(" раз, ")
                    .append(r.duration).append(" мин\n");
        }
        tvWorkoutPlan.setText(history.toString());
    }

    // ==================== ПОДЕЛИТЬСЯ РЕЗУЛЬТАТОМ ====================

    private void shareWorkoutResult() {
        String shareText = "🏆 Мои результаты тренировки в SmartForma!\n\n" +
                "📅 " + new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date()) + "\n" +
                "🏋️ Упражнение: " + etExerciseName.getText().toString() + "\n" +
                "🔄 Повторений: " + etRepetitions.getText().toString() + "\n" +
                "⏱️ Время: " + etDuration.getText().toString() + " минут\n" +
                (currentBMI != null ? "📊 ИМТ: " + currentBMI + "\n" : "") +
                "\n🔥 Присоединяйся к SmartForma и начни свой путь к здоровью!\n" +
                "#SmartForma #Фитнес #Здоровье #Тренировки";

        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_TEXT, shareText);
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, "Мои результаты в SmartForma");

        startActivity(Intent.createChooser(shareIntent, "Поделиться результатом"));
    }

    // ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ====================

    private void showChoiceDialog() {
        String[] options = {"Сделать фото камерой", "Выбрать из галереи"};
        new AlertDialog.Builder(this)
                .setTitle("Что сделать с фото?")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) checkCameraPermission();
                    else openGallery();
                }).show();
    }

    private void checkCameraPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            openCamera();
        } else {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, 100);
        }
    }

    private void openCamera() {
        File photoFile = new File(getCacheDir(), "photo_" + System.currentTimeMillis() + ".jpg");
        currentPhotoUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", photoFile);
        cameraLauncher.launch(currentPhotoUri);
    }

    private void openGallery() {
        galleryLauncher.launch("image/*");
    }

    // ==================== AI РЕКОМЕНДАЦИИ ====================

    private void getAIRecommendation() {
        tvRecommendation.setText("ИИ анализирует фото и подбирает программу...");
        btnAI.setEnabled(false);

        new Thread(() -> {
            InputStream is = null;
            String lastError = null;
            boolean success = false;

            try {
                is = getContentResolver().openInputStream(currentPhotoUri);
                Bitmap bitmap = BitmapFactory.decodeStream(is);
                if (bitmap == null) {
                    runOnUiThread(() -> {
                        tvRecommendation.setText("Не удалось загрузить изображение");
                        btnAI.setEnabled(true);
                    });
                    return;
                }

                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                bitmap.compress(Bitmap.CompressFormat.JPEG, 80, baos);
                byte[] imageBytes = baos.toByteArray();
                String base64Image = Base64.encodeToString(imageBytes, Base64.NO_WRAP);
                bitmap.recycle();

                String studioInfo = "Фитнес-студия 'Гасан' (Gasan Stretching) в Ярославле предлагает следующие направления: " +
                        "силовые тренировки, сайкл (велотренировки), здоровая спина, стретчинг, йога, пилатес, танцы, " +
                        "функциональный тренинг, занятия для женщин (женское здоровье), тренировки в гамаках. " +
                        "Также в студии можно пройти курс массажа (общий, спортивный, расслабляющий).";

                String contentText = (currentBMI != null) ?
                        "Ты — профессиональный тренер. " + studioInfo + " ИМТ: " + currentBMI + ". Анализируй фото и составь программу." :
                        "Ты — профессиональный тренер. " + studioInfo + " Анализируй фото и составь программу.";

                for (int i = 0; i < FALLBACK_MODELS.length; i++) {
                    String currentModel = FALLBACK_MODELS[i];

                    JSONObject json = new JSONObject();
                    json.put("model", currentModel);
                    json.put("max_tokens", 1500);

                    JSONArray messages = new JSONArray();
                    JSONObject userMessage = new JSONObject();
                    userMessage.put("role", "user");

                    JSONArray contentParts = new JSONArray();
                    contentParts.put(new JSONObject().put("type", "text").put("text", contentText));
                    JSONObject imagePart = new JSONObject();
                    imagePart.put("type", "image_url");
                    imagePart.put("image_url", "data:image/jpeg;base64," + base64Image);
                    contentParts.put(imagePart);
                    userMessage.put("content", contentParts);
                    messages.put(userMessage);
                    json.put("messages", messages);

                    RequestBody body = RequestBody.create(json.toString(), MediaType.parse("application/json"));
                    Request request = new Request.Builder()
                            .url(OPENROUTER_URL)
                            .header("Authorization", "Bearer " + OPENROUTER_API_KEY)
                            .header("Content-Type", "application/json")
                            .post(body)
                            .build();

                    try (Response response = client.newCall(request).execute()) {
                        if (response.isSuccessful()) {
                            String responseBody = response.body() != null ? response.body().string() : "";
                            JSONObject resultJson = new JSONObject(responseBody);
                            String aiText = resultJson.getJSONArray("choices")
                                    .getJSONObject(0)
                                    .getJSONObject("message")
                                    .getString("content");
                            String finalAiText = aiText;
                            runOnUiThread(() -> {
                                btnAI.setEnabled(true);
                                tvRecommendation.setText(finalAiText);
                            });
                            success = true;
                            break;
                        }
                    } catch (Exception e) {
                        lastError = e.getMessage();
                    }
                }

                if (!success) {
                    String finalError = lastError != null ? lastError : "Ошибка API";
                    runOnUiThread(() -> {
                        btnAI.setEnabled(true);
                        tvRecommendation.setText(finalError);
                    });
                }
            } catch (Exception e) {
                runOnUiThread(() -> {
                    btnAI.setEnabled(true);
                    tvRecommendation.setText("Ошибка: " + e.getMessage());
                });
            } finally {
                if (is != null) try { is.close(); } catch (Exception ignored) {}
            }
        }).start();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 100 && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            openCamera();
        }
    }
}