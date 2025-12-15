package com.example.kursach;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.DirectoryChooser;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

public class MainController {

    @FXML private ListView<String> fileList;
    @FXML private TextArea codeEditor;
    @FXML private TextField fileNameField;
    @FXML private TableView<Commit> commitTable;
    @FXML private TextField commitMessageField;
    @FXML private Label statusLabel;

    private File repoDir;
    private File currentFile;
    private final Gson gson = new Gson();
    private final ObservableList<Commit> commits = FXCollections.observableArrayList();
    private final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static class Commit {
        String id;
        String message;
        String date;

        Commit(String id, String message, String date) {
            this.id = id;
            this.message = message;
            this.date = date;
        }

        public String getId() { return id; }
        public String getMessage() { return message; }
        public String getDate() { return date; }
    }

    @FXML
    private void initialize() {
        commitTable.setItems(commits);
        TableColumn<Commit, String> idColumn = (TableColumn<Commit, String>) commitTable.getColumns().get(0);
        TableColumn<Commit, String> messageColumn = (TableColumn<Commit, String>) commitTable.getColumns().get(1);
        TableColumn<Commit, String> dateColumn = (TableColumn<Commit, String>) commitTable.getColumns().get(2);

        idColumn.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(cellData.getValue().getId()));
        messageColumn.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(cellData.getValue().getMessage()));
        dateColumn.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(cellData.getValue().getDate()));
    }

    public void createRepo(ActionEvent event) {
        DirectoryChooser chooser = new DirectoryChooser();
        repoDir = chooser.showDialog(null);
        if (repoDir != null) {
            new File(repoDir, ".coderepo").mkdir();
            new File(repoDir, ".coderepo/objects").mkdir();
            saveCommits();
            updateStatus("Создан новый репозиторий: " + repoDir.getName());
            refreshFileList();
        }
    }

    public void openRepo(ActionEvent event) {
        DirectoryChooser chooser = new DirectoryChooser();
        repoDir = chooser.showDialog(null);
        if (repoDir != null) {
            File coderepoDir = new File(repoDir, ".coderepo");
            if (coderepoDir.exists() && coderepoDir.isDirectory()) {
                loadCommits();
                updateStatus("Открыт репозиторий: " + repoDir.getName());
                refreshFileList();
                Alert alert = new Alert(Alert.AlertType.INFORMATION);
                alert.setTitle("Успех");
                alert.setHeaderText("Репозиторий открыт");
                alert.setContentText("Папка: " + repoDir.getAbsolutePath() + "\nФайлы и история загружены.");
                alert.showAndWait();
            } else {
                updateStatus("Репозиторий не открыт");
                Alert alert = new Alert(Alert.AlertType.ERROR);
                alert.setTitle("Ошибка");
                alert.setHeaderText("Не валидный репозиторий");
                alert.setContentText("В выбранной папке нет скрытой папки .coderepo");
                alert.showAndWait();
            }
        }
    }

    public void saveCurrentFile(ActionEvent event) {
        if (repoDir == null) { alert("Сначала откройте или создайте репозиторий!"); return; }
        String fileName = fileNameField.getText().trim();
        if (fileName.isEmpty()) { alert("Введите имя файла!"); return; }

        currentFile = new File(repoDir, fileName);
        try (Writer writer = new FileWriter(currentFile)) {
            writer.write(codeEditor.getText());
            refreshFileList();
        } catch (IOException e) {
            alert("Ошибка сохранения файла!");
        }
    }

    public void commitChanges(ActionEvent event) {
        if (repoDir == null) { alert("Репозиторий не открыт!"); return; }
        String message = commitMessageField.getText().trim();
        if (message.isEmpty()) message = "Автоматический коммит";

        String commitId = UUID.randomUUID().toString().substring(0, 8);
        Commit commit = new Commit(commitId, message, LocalDateTime.now().format(dtf));

        File objectDir = new File(repoDir, ".coderepo/objects/" + commitId);
        objectDir.mkdir();
        for (File file : repoDir.listFiles(f -> !f.getName().startsWith(".coderepo") && f.isFile())) {
            try {
                Files.copy(file.toPath(), Paths.get(objectDir.getPath(), file.getName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {}
        }

        commits.add(0, commit);
        saveCommits();
        commitMessageField.clear();
        alert("Коммит успешно создан: " + commitId);
    }

    public void checkoutCommit(ActionEvent event) {
        Commit selected = commitTable.getSelectionModel().getSelectedItem();
        if (selected == null || repoDir == null) { alert("Выберите коммит!"); return; }

        File objectDir = new File(repoDir, ".coderepo/objects/" + selected.id);
        if (!objectDir.exists()) { alert("Файлы коммита не найдены!"); return; }

        for (File file : repoDir.listFiles(f -> !f.getName().startsWith(".") && f.isFile())) {
            file.delete();
        }

        for (File file : objectDir.listFiles()) {
            try {
                Files.copy(file.toPath(), Paths.get(repoDir.getPath(), file.getName()));
            } catch (IOException ignored) {}
        }

        refreshFileList();
        codeEditor.clear();
        updateStatus("Откат к коммиту " + selected.id);
        alert("Успешно откатились к коммиту " + selected.id);
    }

    private void refreshFileList() {
        fileList.getItems().clear();
        if (repoDir != null) {
            File[] files = repoDir.listFiles(f -> f.isFile() && !f.getName().startsWith("."));
            if (files != null) {
                for (File f : files) fileList.getItems().add(f.getName());
            }
        }
        fileList.setOnMouseClicked(e -> {
            String selected = fileList.getSelectionModel().getSelectedItem();
            if (selected != null) {
                currentFile = new File(repoDir, selected);
                fileNameField.setText(selected);
                try {
                    codeEditor.setText(new String(Files.readAllBytes(currentFile.toPath())));
                } catch (IOException ex) {
                    codeEditor.clear();
                }
            }
        });
    }

    private void loadCommits() {
        File commitsFile = new File(repoDir, ".coderepo/commits.json");
        if (commitsFile.exists()) {
            try (Reader reader = new FileReader(commitsFile)) {
                List<Commit> list = gson.fromJson(reader, new TypeToken<List<Commit>>(){}.getType());
                if (list != null) commits.setAll(list);
            } catch (IOException ignored) {}
        }
    }

    private void saveCommits() {
        File commitsFile = new File(repoDir, ".coderepo/commits.json");
        try (Writer writer = new FileWriter(commitsFile)) {
            gson.toJson(commits, writer);
        } catch (IOException ignored) {}
    }

    private void updateStatus(String text) {
        statusLabel.setText(text);
    }

    private void alert(String text) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, text);
        a.setHeaderText(null);
        a.showAndWait();
    }

    public void exitApp(ActionEvent event) {
        System.exit(0);
    }
}