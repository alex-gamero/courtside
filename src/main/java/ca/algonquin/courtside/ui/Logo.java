package ca.algonquin.courtside.ui;

import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;

/** The Courtside mark drawn with shapes: a court from above with the ball on the line. */
public class Logo extends Pane {

    public Logo(double size, String bg, String line) {
        setPrefSize(size, size);
        setMinSize(size, size);
        setMaxSize(size, size);
        double cw = size * .66, ch = size * .44, cx = (size - cw) / 2, cy = (size - ch) / 2 + size * .02, sw = Math.max(1.5, size * .05);

        Rectangle tile = new Rectangle(size, size, Color.web(bg));
        tile.setArcWidth(size * .48);
        tile.setArcHeight(size * .48);

        Rectangle court = new Rectangle(cx, cy, cw, ch);
        court.setFill(Color.TRANSPARENT);
        court.setStroke(Color.web(line));
        court.setStrokeWidth(sw);

        Line mid = new Line(size / 2, cy, size / 2, cy + ch);
        mid.setStroke(Color.web(line));
        mid.setStrokeWidth(sw);

        Circle centre = new Circle(size / 2, cy + ch / 2, ch * .21, Color.TRANSPARENT);
        centre.setStroke(Color.web(line));
        centre.setStrokeWidth(sw);

        Circle ball = new Circle(cx + cw, cy, size * .1, Color.web("#C8F169"));
        ball.setStroke(Color.web(bg));
        ball.setStrokeWidth(sw);

        getChildren().addAll(tile, court, mid, centre, ball);
        setAccessibleText("Courtside logo");
    }
}
