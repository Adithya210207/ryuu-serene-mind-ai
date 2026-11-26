package serene;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

/**
 * The big picture of a companion (home panels, chat backdrop, right-hand stage).
 * Uses assets/images/<companion>.png when it exists; otherwise a calm "aura":
 * soft gradient, slowly breathing rings and the companion's Tamil letter.
 */
public final class Art {
    private Art() {}

    /** focusY: which part of a photo to keep when cropping (0 = top). */
    public static Node portrait(Companion c, double focusY, boolean breathing) {
        Image img = Main.image(c);
        if (img != null) return new Cover(img, focusY);

        StackPane aura = new StackPane();
        aura.getStyleClass().add("aura");
        aura.setStyle(Ui.accentVars(c));
        aura.setMinSize(0, 0);

        Region wash = new Region();
        wash.getStyleClass().add("aura-wash");

        StackPane rings = new StackPane();
        rings.setMouseTransparent(true);
        rings.setMinSize(0, 0);
        StackPane.setAlignment(rings, Pos.CENTER);
        Timeline tl = new Timeline();
        double[] radii = {70, 120, 175, 235};
        for (int k = 0; k < radii.length; k++) {
            Circle ring = new Circle(radii[k]);
            ring.getStyleClass().add("aura-ring");
            ring.setOpacity(0.55 - k * 0.11);
            rings.getChildren().add(ring);
            // 4 s in, 4 s out: the same slow rhythm as calm breathing
            tl.getKeyFrames().addAll(
                    new KeyFrame(Duration.ZERO, new KeyValue(ring.scaleXProperty(), 0.92), new KeyValue(ring.scaleYProperty(), 0.92)),
                    new KeyFrame(Duration.seconds(4), new KeyValue(ring.scaleXProperty(), 1.08, Interpolator.EASE_BOTH),
                            new KeyValue(ring.scaleYProperty(), 1.08, Interpolator.EASE_BOTH)),
                    new KeyFrame(Duration.seconds(8), new KeyValue(ring.scaleXProperty(), 0.92, Interpolator.EASE_BOTH),
                            new KeyValue(ring.scaleYProperty(), 0.92, Interpolator.EASE_BOTH)));
        }
        Circle core = new Circle(46);
        core.getStyleClass().add("aura-core");
        rings.getChildren().add(core);
        tl.setCycleCount(Timeline.INDEFINITE);
        if (breathing) {
            aura.sceneProperty().addListener((o, a, sc) -> { if (sc == null) tl.stop(); else tl.play(); });
        }

        Label glyph = new Label(c.glyph());
        glyph.getStyleClass().add("aura-glyph");
        glyph.setMouseTransparent(true);

        // keep the rings centred in the upper part (the name sits at the bottom)
        rings.translateYProperty().bind(aura.heightProperty().multiply(-0.12));
        glyph.translateYProperty().bind(aura.heightProperty().multiply(-0.12));

        aura.getChildren().addAll(wash, rings, glyph);
        return aura;
    }
}
