package ca.algonquin.courtside.ui;

import javafx.scene.Group;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;

/**
 * The faint half court drawn in the League setup band (see the M2 Figma frame).
 * Purely decoration: it ignores the mouse and screen readers skip it.
 */
public class CourtDrawing extends Pane {

    private static final double DESIGN_WIDTH = 1280;
    private static final double DESIGN_X = 560;

    private final Group court = new Group();

    public CourtDrawing() {
        Color line = Color.web("#F4F1EA", 0.22);
        Rectangle outline = new Rectangle(0, 0, 360, 200);
        outline.setFill(Color.TRANSPARENT);
        outline.setStroke(line);
        outline.setStrokeWidth(1.5);
        Line half = new Line(180, 0, 180, 200);
        half.setStroke(line);
        half.setStrokeWidth(1.5);
        Circle centre = new Circle(180, 100, 35, Color.TRANSPARENT);
        centre.setStroke(line);
        centre.setStrokeWidth(1.5);
        court.getChildren().addAll(outline, half, centre);

        // Players: home side in green, away side in grey, same spots as the mockup.
        double[][] home = {{56, 46}, {96, 116}, {136, 166}};
        double[][] away = {{236, 56}, {286, 106}, {306, 176}};
        for (double[] p : home) court.getChildren().add(new Circle(p[0], p[1], 6, Color.web("#4E7A3A")));
        for (double[] p : away) court.getChildren().add(new Circle(p[0], p[1], 6, Color.web("#6E7368")));

        getChildren().add(court);
        setMouseTransparent(true);
        setFocusTraversable(false);
        setAccessibleText(null);
        setMinSize(0, 0);
    }

    /** Keeps the court in the same spot, relative to the band width, as in the 1280-wide design. */
    @Override
    protected void layoutChildren() {
        court.relocate(Math.round(getWidth() * DESIGN_X / DESIGN_WIDTH), 60);
    }
}
