package com.putkov.course_work2.core;

import com.putkov.course_work2.model.ErrorRecord;
import com.putkov.course_work2.model.ScanReport;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicBoolean;

public class SurfaceScanner {

    private static final int BLOCK_SIZE   = 1024 * 1024;   // 1 МБ на блок
    private static final long SCAN_LIMIT  = 2L * 1024 * 1024 * 1024; // 2 ГБ макс
    private static final long BAD_THRESHOLD_MS = 500;       // >500мс → плохой блок

    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    public void cancel() { cancelled.set(true); }

    /**
     * @param drive      "C:", "D:" и т.д.
     * @param onProgress вызывается с долей [0.0 .. 1.0]
     */
    public ScanReport scan(String drive, Consumer<Double> onProgress) {

        //убираем ":" и формируем путь к raw-устройству Windows
        String letter = drive.replace(":", "").replace("\\", "");
        String path   = "\\\\.\\" + letter + ":";

        List<ErrorRecord> errors  = new ArrayList<>();
        List<String>      badList = new ArrayList<>();
        long totalBlocks = SCAN_LIMIT / BLOCK_SIZE;
        long blocksRead  = 0;
        long badCount    = 0;

        try (RandomAccessFile raf = new RandomAccessFile(path, "r")) {

            byte[] buf = new byte[BLOCK_SIZE];

            for (long offset = 0; offset < SCAN_LIMIT; offset += BLOCK_SIZE) {

                if (cancelled.get()) {
                    errors.add(new ErrorRecord("⛔ Сканирование прерван пользователем"));
                    break;
                }

                long t0 = System.currentTimeMillis();
                int  read;

                try {
                    raf.seek(offset);
                    read = raf.read(buf);
                } catch (IOException ex) {
                    badCount++;
                    long sectorStart = offset / 512;
                    String msg = String.format(
                            "⛔ Bad sector область: блок %d (сектора %d–%d) — %s",
                            blocksRead, sectorStart, sectorStart + 2047, ex.getMessage()
                    );
                    badList.add(msg);
                    errors.add(new ErrorRecord(msg));
                    blocksRead++;
                    onProgress.accept((double) blocksRead / totalBlocks);
                    continue;
                }

                if (read <= 0) break; // конец диска раньше лимита

                long elapsed = System.currentTimeMillis() - t0;
                if (elapsed > BAD_THRESHOLD_MS) {
                    badCount++;
                    long sectorStart = offset / 512;
                    String msg = String.format(
                            "⚠ Медленный блок %d (сектора %d–%d): %d мс",
                            blocksRead, sectorStart, sectorStart + 2047, elapsed
                    );
                    badList.add(msg);
                    errors.add(new ErrorRecord(msg));
                }

                blocksRead++;
                onProgress.accept((double) blocksRead / totalBlocks);
            }

        } catch (IOException ex) {
            errors.add(new ErrorRecord(
                    "❌ Не удалось открыть устройство " + path +
                            " (запустите приложение от администратора): " + ex.getMessage()
            ));
            return new ScanReport(drive, errors, "❌ Ошибка доступа к диску");
        }

        //summary
        String summary;
        if (cancelled.get()) {
            summary = String.format(
                    "⛔ Прервано\n📦 Проверено блоков: %d из %d\n🔴 Проблемных: %d",
                    blocksRead, totalBlocks, badCount
            );
        } else if (badCount == 0) {
            summary = String.format(
                    "✔ Поверхностное сканирование завершено\n" +
                            "📦 Проверено блоков: %d (%.1f ГБ)\n🟢 Повреждённых секторов не обнаружено",
                    blocksRead, (double) blocksRead / 1024
            );
        } else {
            summary = String.format(
                    "⚠ Сканирование завершено\n📦 Проверено: %d блоков\n🔴 Проблемных блоков: %d",
                    blocksRead, badCount
            );
        }

        return new ScanReport(drive, errors, summary);
    }
}