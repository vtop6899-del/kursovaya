module com.example.kursach {
    requires javafx.controls;
    requires javafx.fxml;
    requires com.google.gson;
    requires org.kordamp.bootstrapfx.core;

    opens com.example.kursach to javafx.fxml, gson;  // ←←←← ОДНА строка, через запятую

    exports com.example.kursach;
}