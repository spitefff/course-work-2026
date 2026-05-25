package com.putkov.course_work2.core;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.concurrent.TimeUnit;

public class CommandExecutor {

    public static String execute(String command, long timeoutSec) throws Exception {

        ProcessBuilder builder = new ProcessBuilder(
                "cmd.exe", "/c", "chcp 65001 > nul && " + command
        );
        builder.redirectErrorStream(true);

        Process process = builder.start();

        //отправляем "N" на stdin, если chkdsk спросит "Would you like to schedule this volume? (Y/N)"
        Thread stdinThread = new Thread(() -> {
            try (BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(process.getOutputStream()))) {
                //небольшая пауза, даём chkdsk время задать вопрос
                Thread.sleep(2000);
                writer.write("N\n");
                writer.flush();
            } catch (Exception ignored) {}
        });
        stdinThread.setDaemon(true);
        stdinThread.start();

        //читаем вывод в отдельном потоке
        StringBuilder output = new StringBuilder();
        Thread readerThread = new Thread(() -> {
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(process.getInputStream(),
                            java.nio.charset.StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    output.append(line).append("\n");
                }
            } catch (Exception ignored) {}
        });
        readerThread.setDaemon(true);
        readerThread.start();

        boolean finished = process.waitFor(timeoutSec, TimeUnit.SECONDS);

        if (!finished) {
            process.destroyForcibly();
            output.append("\n[⚠ Процесс прерван по таймауту: ")
                    .append(timeoutSec).append(" сек]\n");
        }

        readerThread.join(2000);
        return output.toString();
    }
}