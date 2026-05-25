package com.putkov.course_work2.service;

import com.putkov.course_work2.core.ChkDskRunner;
import com.putkov.course_work2.core.SurfaceScanner;
import com.putkov.course_work2.model.ErrorRecord;
import com.putkov.course_work2.model.ErrorRecord.ErrorType;
import com.putkov.course_work2.model.ScanReport;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class DiskService {

    private final ChkDskRunner runner = new ChkDskRunner();
    private volatile SurfaceScanner currentScanner;

    public ScanReport scan(String drive) throws Exception {
        String output = runner.runCheck(drive);
        return new ScanReport(drive, parse(output), extractSummary(output));
    }



    public ScanReport fixOffline(String drive) throws Exception {
        String output = runner.runFixOffline(drive);
        return new ScanReport(drive, parseOffline(output), extractSummary(output));
    }

    public ScanReport surfaceScan(String drive, Consumer<Double> onProgress) {
        currentScanner = new SurfaceScanner();
        return currentScanner.scan(drive, onProgress);
    }

    public void cancelSurfaceScan() {
        if (currentScanner != null) currentScanner.cancel();
    }

    //категоризация
    private ErrorType classify(String line) {
        String lower = line.toLowerCase();

        if (lower.contains("mft")         ||
                lower.contains("master file") ||
                lower.contains("metadata")    ||
                lower.contains("метадан")     ||
                lower.contains("inode")       ||
                lower.contains("directory")   ||
                lower.contains("каталог")) {
            return ErrorType.MFT;
        }

        if (lower.contains("lost")       ||
                lower.contains("orphan")     ||
                lower.contains("потер")      ||
                lower.contains("allocation") ||
                lower.contains("кластер")) {
            return ErrorType.LOST_CLUSTER;
        }

        if (lower.contains("cross")     ||
                lower.contains("shared")    ||
                lower.contains("перекрёст") ||
                lower.contains("перекрест")) {
            return ErrorType.CROSS_LINK;
        }

        if (lower.contains("bad sector") ||
                lower.contains("unreadable") ||
                lower.contains("нечитаем")) {
            return ErrorType.BAD_SECTOR;
        }

        return ErrorType.GENERAL;
    }


    //PARSE для Scan (chkdsk без флагов)
    private List<ErrorRecord> parse(String output) {
        List<ErrorRecord> errors = new ArrayList<>();
        String lowerOutput = output.toLowerCase();

        if (lowerOutput.contains("cannot run") ||
                lowerOutput.contains("не удается") ||
                lowerOutput.contains("schedule")   ||
                lowerOutput.contains("перенести")) {
            errors.add(new ErrorRecord(
                    "Диск используется системой. Используйте кнопку «Fix»",
                    ErrorType.INFO
            ));
            return errors;
        }

        for (String line : output.split("\n")) {
            String lower = line.toLowerCase();

            //пропускаем статистику с нулями (это не ошибки)
            if (lower.contains("0 kb in bad sectors")  ||
                    lower.contains("0 unindexed")           ||
                    lower.contains("phase duration")        ||
                    lower.contains("0 lost")                ||
                    lower.contains("duration:")) {
                continue;
            }

            if (lower.contains("error")
                    || lower.contains("corrupt")
                    || lower.contains("bad sector")
                    || lower.contains("failed")
                    || lower.contains("lost")
                    || lower.contains("cross")
                    || lower.contains("dirty")
                    || lower.contains("грязн")
                    || lower.contains("ошиб")
                    || lower.contains("поврежд")
                    || lower.contains("потер")) {
                errors.add(new ErrorRecord(line.trim(), classify(line)));
            }
        }

        if (errors.isEmpty()) {
            if (lowerOutput.contains("no problems")      ||
                    lowerOutput.contains("не обнаруж")       ||
                    lowerOutput.contains("found no problems")) {
                errors.add(new ErrorRecord("Ошибки не обнаружены", ErrorType.INFO));
            } else {
                errors.add(new ErrorRecord("Проверка завершена", ErrorType.INFO));
            }
        }

        return errors;
    }


    //PARSE для Fix (/f)
    private List<ErrorRecord> parseOffline(String output) {
        List<ErrorRecord> errors = new ArrayList<>();
        String lowerOutput = output.toLowerCase();

        if (lowerOutput.contains("cannot run") ||
                lowerOutput.contains("не удается") ||
                lowerOutput.contains("schedule")   ||
                lowerOutput.contains("перенести")) {
            errors.add(new ErrorRecord(
                    "Исправление запланировано: chkdsk /f выполнится при перезагрузке",
                    ErrorType.INFO
            ));
            return errors;
        }

        for (String line : output.split("\n")) {
            String lower = line.toLowerCase();

            // --- Пропускаем статистику с нулями ---
            if (lower.contains("0 kb in bad sectors") ||
                    lower.contains("0 unindexed")          ||
                    lower.contains("phase duration")       ||
                    lower.contains("0 lost")               ||
                    lower.contains("duration:")) {
                continue;
            }

            if (lower.contains("error")      ||
                    lower.contains("corrupt")    ||
                    lower.contains("bad sector") ||
                    lower.contains("failed")     ||
                    lower.contains("dirty")      ||
                    lower.contains("грязн")      ||
                    lower.contains("ошиб")       ||
                    lower.contains("поврежд")) {
                errors.add(new ErrorRecord(line.trim(), classify(line)));
            }
        }

        if (errors.isEmpty()) {
            errors.add(new ErrorRecord(
                    "Исправление завершено, ошибок не найдено", ErrorType.INFO
            ));
        }

        return errors;
    }

    //summary
    private String extractSummary(String output) {
        StringBuilder summary = new StringBuilder();
        boolean hasStatus = false;

        for (String line : output.split("\n")) {
            String lower = line.toLowerCase();

            if (lower.contains("no problems")       ||
                    lower.contains("не обнаруж")        ||
                    lower.contains("found no problems")) {
                summary.append("✔ Ошибки не обнаружены\n");
                hasStatus = true;
            }
            if (lower.contains("bad sectors") || lower.contains("поврежден")) {
                if (line.matches(".*\\b0\\b.*")) {
                    summary.append("✔ Повреждённые сектора: 0\n");
                } else {
                    summary.append("[!!] ").append(line.trim()).append("\n");
                }
            }
            if (lower.contains("total disk space") || lower.contains("всего на диске")) {
                String digits = line.replaceAll("[^0-9 ]", "").trim();
                summary.append("💽 Общий объём диска: ").append(digits).append(" KB\n");
            }
            if (lower.contains("allocation units available") || lower.contains("доступно единиц")) {
                String digits = line.replaceAll("[^0-9 ]", "").trim();
                summary.append("📂 Свободных кластеров: ").append(digits).append("\n");
                continue;
            }
            if (lower.contains("available on disk") || lower.contains("свободно на диске")) {
                String digits = line.replaceAll("[^0-9 ]", "").trim();
                summary.append("📂 Свободно: ").append(digits).append(" KB\n");            }
            if (lower.contains("total duration") || lower.contains("длительность")) {
                String cleaned = line
                        .replace("Total duration:", "")
                        .replace("Общая длительность:", "")
                        .trim();
                summary.append("⏱ Время проверки: ").append(cleaned).append("\n");
            }
        }

        if (!hasStatus) summary.insert(0, "[OK] Проверка завершена\n");
        return summary.isEmpty() ? output : summary.toString();
    }
}