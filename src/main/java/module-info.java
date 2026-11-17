module ca.algonquin.courtside {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.sql;
    requires org.xerial.sqlitejdbc;

    opens ca.algonquin.courtside.ui to javafx.fxml;
    exports ca.algonquin.courtside;
}
