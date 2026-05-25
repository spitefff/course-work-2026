package com.putkov.course_work2.app;

import com.putkov.course_work2.ui.MainView;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class Main extends Application {

    @Override
    public void start(Stage stage) {

        MainView view = new MainView();

        Scene scene = new Scene(view.createView());

        stage.setTitle("Disk Checker");
        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}