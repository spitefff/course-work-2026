package com.putkov.course_work2.ui;

import com.putkov.course_work2.model.ScanReport;
import com.putkov.course_work2.service.DiskService;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class MainView {

    private final DiskService service = new DiskService();

    //храним последний отчёт для экспорта
    private ScanReport lastReport = null;

    public VBox createView() {

        //выбор диска
        ComboBox<String> driveBox = new ComboBox<>();
        for (File root : File.listRoots()) {
            driveBox.getItems().add(root.getAbsolutePath().replace("\\", ""));
        }
        if (!driveBox.getItems().isEmpty()) {
            driveBox.setValue(driveBox.getItems().get(0));
        }

        //кнопки
        Button scanButton    = new Button("Scan");
        Button fixButton     = new Button("Fix");
        Button surfaceButton = new Button("Surface Scan");
        Button stopButton    = new Button("⛔ Стоп");
        Button exportButton  = new Button("💾 Сохранить отчёт");

        stopButton.setVisible(false);
        stopButton.setStyle("-fx-background-color: #e74c3c; -fx-text-fill: white;");
        exportButton.setDisable(true); // активируется после первого скана
        exportButton.setStyle("-fx-background-color: #27ae60; -fx-text-fill: white;");

        scanButton.setTooltip(new Tooltip("chkdsk — быстрая проверка файловой системы"));
        fixButton.setTooltip(new Tooltip("chkdsk /f — исправление ошибок файловой системы"));
        surfaceButton.setTooltip(new Tooltip("Поверхностное сканирование секторов (первые 2 ГБ)"));
        exportButton.setTooltip(new Tooltip("Сохранить результат проверки в .txt файл"));

        HBox buttonRow1 = new HBox(8,
                scanButton, fixButton, surfaceButton, stopButton);
        HBox buttonRow2 = new HBox(8, exportButton);

        //прогресс бар
        ProgressBar progressBar = new ProgressBar(0);
        progressBar.setPrefWidth(Double.MAX_VALUE);
        progressBar.setVisible(false);

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setMaxSize(24, 24);
        spinner.setVisible(false);

        Label progressLabel = new Label("");
        HBox progressRow = new HBox(8, spinner, progressLabel);

        //статус
        Label statusLabel = new Label("Готово");

        //список ошибок
        ListView<String> errorList = new ListView<>();
        VBox.setVgrow(errorList, Priority.ALWAYS);

        //summary
        TextArea summaryArea = new TextArea();
        summaryArea.setEditable(false);
        summaryArea.setWrapText(true);
        summaryArea.setPrefRowCount(5);

        //кнопки-массив для блокировки
        Button[] allButtons = {
                scanButton, fixButton, surfaceButton, stopButton
        };



        scanButton.setOnAction(e -> runSimpleTask(
                () -> service.scan(driveBox.getValue()),
                "Сканирование...",
                errorList, summaryArea, exportButton,
                spinner, progressBar, progressLabel, statusLabel,
                allButtons
        ));

        fixButton.setOnAction(e -> runSimpleTask(
                () -> service.fixOffline(driveBox.getValue()),
                "Исправление ошибок...",
                errorList, summaryArea, exportButton,
                spinner, progressBar, progressLabel, statusLabel,
                allButtons
        ));


        surfaceButton.setOnAction(e -> runSurfaceTask(
                driveBox.getValue(),
                errorList, summaryArea, exportButton,
                spinner, progressBar, progressLabel, statusLabel,
                allButtons
        ));

        stopButton.setOnAction(e -> service.cancelSurfaceScan());

        //экспорт отчетв
        exportButton.setOnAction(e -> {
            if (lastReport == null) return;

            FileChooser chooser = new FileChooser();
            chooser.setTitle("Сохранить отчёт");
            chooser.setInitialFileName("disk_report_" +
                    LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
                    + ".txt");
            chooser.getExtensionFilters().add(
                    new FileChooser.ExtensionFilter("Текстовый файл", "*.txt")
            );

            //получаем Stage из любого элемента сцены
            File file = chooser.showSaveDialog(exportButton.getScene().getWindow());
            if (file == null) return;

            try (PrintWriter pw = new PrintWriter(new FileWriter(file))) {
                pw.println("=== DISK CHECKER REPORT ===");
                pw.println("Диск: " + lastReport.getDrive());
                pw.println("Дата: " + LocalDateTime.now()
                        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")));
                pw.println();
                pw.println("--- ОШИБКИ ---");
                lastReport.getErrors().forEach(err -> pw.println(err.toString()));
                pw.println();
                pw.println("--- СВОДКА ---");
                pw.println(lastReport.getSummary());

                statusLabel.setText("Отчёт сохранён: " + file.getName());
            } catch (Exception ex) {
                statusLabel.setText("Ошибка сохранения: " + ex.getMessage());
            }
        });


        VBox layout = new VBox(10,
                driveBox,
                buttonRow1,
                buttonRow2,
                progressBar,
                progressRow,
                statusLabel,
                errorList,
                summaryArea
        );
        layout.setPrefSize(650, 580);
        layout.setStyle("-fx-padding: 12;");

        return layout;
    }


    // Scan/Fix крутилка
    private void runSimpleTask(
            TaskSupplier supplier,
            String statusText,
            ListView<String> errorList,
            TextArea summaryArea,
            Button exportButton,
            ProgressIndicator spinner,
            ProgressBar progressBar,
            Label progressLabel,
            Label statusLabel,
            Button[] buttons
    ) {
        Task<ScanReport> task = new Task<>() {
            @Override
            protected ScanReport call() throws Exception {
                return supplier.get();
            }
        };

        task.setOnRunning(e -> {
            spinner.setVisible(true);
            progressBar.setVisible(false);
            progressLabel.setText("");
            statusLabel.setText(statusText);
            buttons[buttons.length - 1].setVisible(false);
            for (int i = 0; i < buttons.length - 1; i++) buttons[i].setDisable(true);
        });

        task.setOnSucceeded(e -> onDone(task.getValue(), errorList, summaryArea,
                exportButton, spinner, progressBar, progressLabel, statusLabel, buttons));

        task.setOnFailed(e -> {
            task.getException().printStackTrace();
            statusLabel.setText("Ошибка: " + task.getException().getMessage());
            resetUI(spinner, progressBar, progressLabel, statusLabel, buttons);
        });

        new Thread(task, "simple-task").start();
    }


    //surface Scan, прогресс + Стоп
    private void runSurfaceTask(
            String drive,
            ListView<String> errorList,
            TextArea summaryArea,
            Button exportButton,
            ProgressIndicator spinner,
            ProgressBar progressBar,
            Label progressLabel,
            Label statusLabel,
            Button[] buttons
    ) {
        Task<ScanReport> task = new Task<>() {
            @Override
            protected ScanReport call() {
                return service.surfaceScan(drive, progress ->
                        Platform.runLater(() -> {
                            progressBar.setProgress(progress);
                            int pct = (int) (progress * 100);
                            long block = (long) (progress * 2048);
                            progressLabel.setText(pct + "% — блок " + block + " / 2048");
                        })
                );
            }
        };

        task.setOnRunning(e -> {
            spinner.setVisible(false);
            progressBar.setProgress(0);
            progressBar.setVisible(true);
            progressLabel.setText("0% — блок 0 / 2048");
            statusLabel.setText("Поверхностное сканирование...");
            buttons[buttons.length - 1].setVisible(true);
            for (int i = 0; i < buttons.length - 1; i++) buttons[i].setDisable(true);
        });

        task.setOnSucceeded(e -> onDone(task.getValue(), errorList, summaryArea,
                exportButton, spinner, progressBar, progressLabel, statusLabel, buttons));

        task.setOnFailed(e -> {
            task.getException().printStackTrace();
            statusLabel.setText("Ошибка: " + task.getException().getMessage());
            resetUI(spinner, progressBar, progressLabel, statusLabel, buttons);
        });

        new Thread(task, "surface-scan").start();
    }

    private void onDone(
            ScanReport report,
            ListView<String> errorList,
            TextArea summaryArea,
            Button exportButton,
            ProgressIndicator spinner,
            ProgressBar progressBar,
            Label progressLabel,
            Label statusLabel,
            Button[] buttons
    ) {
        lastReport = report; // сохраняем для экспорта

        errorList.getItems().clear();
        // toString() у ErrorRecord теперь возвращает иконку + тип + сообщение
        report.getErrors().forEach(err -> errorList.getItems().add(err.toString()));
        summaryArea.setText(report.getSummary());

        exportButton.setDisable(false); // активируем кнопку экспорта
        resetUI(spinner, progressBar, progressLabel, statusLabel, buttons);
    }

    private void resetUI(
            ProgressIndicator spinner,
            ProgressBar progressBar,
            Label progressLabel,
            Label statusLabel,
            Button[] buttons
    ) {
        spinner.setVisible(false);
        progressBar.setVisible(false);
        progressLabel.setText("");
        statusLabel.setText("Готово");
        buttons[buttons.length - 1].setVisible(false);
        for (int i = 0; i < buttons.length - 1; i++) buttons[i].setDisable(false);
    }

    @FunctionalInterface
    interface TaskSupplier {
        ScanReport get() throws Exception;
    }
}