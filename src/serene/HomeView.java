package serene;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Home: full-height panels side by side, one per companion.
 * The hovered panel widens (animated) and reveals the companion's words + "Talk to ...".
 */
public final class HomeView extends StackPane {
    private final Label status = new Label("Waking up Ollama…");
    private final Circle statusDot = new Circle(4);
    private final Timeline breath = Ui.breathe(statusDot);

    public HomeView(Consumer<Companion> open, CompletableFuture<Boolean> ollama) {
        getStyleClass().add("home");

        Duo duo = new Duo();
        for (int k = 0; k < Companion.ALL.size(); k++) {
            Companion c = Companion.ALL.get(k);
            Node p = panel(c, k, duo, open);
            duo.add(p);
            Ui.rise(p, 70, 650, 120 + k * 120);
        }
        duo.setOnMouseExited(e -> duo.focus(-1));

        // ---- floating top bar (mouse-transparent so hover reaches the panels)
        Label logo = new Label("SERENE");
        logo.getStyleClass().add("logo");
        Label logoSub = new Label("mind · a quiet place to talk");
        logoSub.getStyleClass().add("logo-sub");
        VBox brand = new VBox(-4, logo, logoSub);

        statusDot.getStyleClass().addAll("dot", "dot-busy");
        breath.play();
        sceneProperty().addListener((o, a, sc) -> { if (sc == null) breath.stop(); });
        status.getStyleClass().add("home-status-text");
        HBox pill = new HBox(8, statusDot, status);
        pill.setAlignment(Pos.CENTER);
        pill.getStyleClass().add("glass-pill");

        HBox top = new HBox(brand, Ui.grow(), pill);
        top.setAlignment(Pos.CENTER_LEFT);
        top.setPadding(new Insets(22, 28, 0, 28));
        top.setMaxHeight(Region.USE_PREF_SIZE);
        top.setMouseTransparent(true);
        StackPane.setAlignment(top, Pos.TOP_CENTER);

        Label hint = new Label("hover to meet them  ·  click to talk  ·  English or Tanglish  ·  100% private, stays on this computer");
        hint.getStyleClass().add("home-hint");
        hint.setMouseTransparent(true);
        StackPane.setAlignment(hint, Pos.BOTTOM_CENTER);
        StackPane.setMargin(hint, new Insets(0, 0, 18, 0));

        getChildren().addAll(duo, top, hint);
        Ui.rise(top, -20, 600, 50);

        ollama.thenAcceptAsync(ok -> {
            List<String> have = ok ? Ollama.models() : List.of();
            String model = have.isEmpty() ? null : Main.resolveModel(have);
            if (model != null) Main.currentModel = model;
            Platform.runLater(() -> showStatus(ok, model));
        });
    }

    private void showStatus(boolean ok, String model) {
        breath.stop();
        statusDot.setOpacity(1);
        statusDot.getStyleClass().removeAll("dot-busy", "dot-ok", "dot-error");
        boolean good = ok && model != null;
        statusDot.getStyleClass().add(good ? "dot-ok" : ok ? "dot-busy" : "dot-error");
        status.setText(!ok ? "Ollama not running · offline replies" : model == null ? "No models installed" : "Serene ready");
    }

    // ------------------------------------------------------------ one panel

    private Node panel(Companion c, int index, Duo duo, Consumer<Companion> open) {
        StackPane p = new StackPane();
        p.getStyleClass().add("panel");
        p.setStyle(Ui.accentVars(c));
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(p.widthProperty());
        clip.heightProperty().bind(p.heightProperty());
        p.setClip(clip);

        Node art = Art.portrait(c, 0.12, true);
        Region shade = new Region();
        shade.getStyleClass().add("panel-shade");
        Region wash = new Region();
        wash.getStyleClass().add("panel-wash");
        wash.setOpacity(0.45);

        Label numText = new Label(c.num());
        numText.getStyleClass().add("panel-num");
        Label role = new Label(c.role().toUpperCase());
        role.getStyleClass().add("panel-role");
        HBox num = new HBox(10, numText, role);
        num.setAlignment(Pos.BASELINE_LEFT);
        Region bar = new Region();
        bar.getStyleClass().add("panel-bar");
        Label name = new Label(c.name());
        name.getStyleClass().add("panel-name");
        name.setMinWidth(Region.USE_PREF_SIZE);
        p.widthProperty().addListener((o, a, w) -> {
            double size = Math.max(40, Math.min(84, (w.doubleValue() - 52) / (0.6 * 7)));
            name.setStyle("-fx-font-size: " + Math.round(size) + "px;");
        });
        Label tag = new Label(c.tagline());
        tag.getStyleClass().add("panel-tag");
        tag.setWrapText(true);
        tag.setMinWidth(0);

        Label quote = new Label("“" + c.quote() + "”");
        quote.getStyleClass().add("panel-quote");
        quote.setWrapText(true);
        quote.setMinWidth(0);
        quote.setPrefWidth(420);
        quote.setMaxWidth(420);
        quote.setMinHeight(54);
        quote.setPrefHeight(54);
        quote.setMaxHeight(54);
        quote.setAlignment(Pos.BOTTOM_LEFT);
        Label talk = new Label("Talk to " + c.name() + "   →");
        talk.getStyleClass().add("panel-talk");
        VBox reveal = new VBox(14, quote, talk);
        reveal.setOpacity(0);
        reveal.setTranslateY(14);

        VBox info = new VBox(6, num, bar, name, tag, reveal);
        info.setAlignment(Pos.BOTTOM_LEFT);
        info.setPadding(new Insets(0, 34, 64, 34));
        info.setMaxHeight(Double.MAX_VALUE);
        VBox.setMargin(reveal, new Insets(16, 0, 0, 0));
        StackPane.setAlignment(info, Pos.BOTTOM_LEFT);

        p.getChildren().addAll(art, shade, wash, info);

        ParallelTransition[] running = new ParallelTransition[1];
        duo.revealer(index, in -> {
            if (running[0] != null) running[0].stop();
            running[0] = animate(reveal, wash, in);
        });
        p.setOnMouseEntered(e -> duo.focus(index));
        p.setOnMouseClicked(e -> open.accept(c));
        return p;
    }

    private static ParallelTransition animate(Node reveal, Node wash, boolean in) {
        Duration d = Duration.millis(in ? 340 : 220);
        FadeTransition f = new FadeTransition(d, reveal);
        f.setToValue(in ? 1 : 0);
        TranslateTransition t = new TranslateTransition(d, reveal);
        t.setToY(in ? 0 : 14);
        FadeTransition w = new FadeTransition(d, wash);
        w.setToValue(in ? 1.0 : 0.45);
        ParallelTransition all = new ParallelTransition(f, t, w);
        all.play();
        return all;
    }

    // ------------------------------------------------------------ accordion layout

    /** Lays panels out side by side; widths follow animated weights. */
    private static final class Duo extends Pane {
        private final List<Node> panels = new ArrayList<>();
        private final List<DoubleProperty> weights = new ArrayList<>();
        private final Map<Integer, Consumer<Boolean>> revealers = new HashMap<>();
        private int revealed = -1;
        private Timeline anim;

        void revealer(int idx, Consumer<Boolean> r) { revealers.put(idx, r); }

        void add(Node n) {
            DoubleProperty w = new SimpleDoubleProperty(1);
            w.addListener((o, a, b) -> requestLayout());
            panels.add(n);
            weights.add(w);
            getChildren().add(n);
        }

        void focus(int idx) {
            if (idx != revealed) {
                if (revealed >= 0 && revealers.containsKey(revealed)) revealers.get(revealed).accept(false);
                if (idx >= 0 && revealers.containsKey(idx)) revealers.get(idx).accept(true);
                revealed = idx;
            }
            if (anim != null) anim.stop();
            List<KeyValue> kv = new ArrayList<>();
            for (int k = 0; k < weights.size(); k++) {
                double target = idx < 0 ? 1.0 : (k == idx ? 1.55 : 0.75);
                kv.add(new KeyValue(weights.get(k), target, Interpolator.SPLINE(0.25, 0.8, 0.25, 1.0)));
            }
            anim = new Timeline(new KeyFrame(Duration.millis(520), kv.toArray(new KeyValue[0])));
            anim.play();
        }

        @Override
        protected void layoutChildren() {
            double gap = 2;
            double total = 0;
            for (DoubleProperty w : weights) total += w.get();
            double avail = getWidth() - gap * (panels.size() - 1);
            double x = 0;
            for (int k = 0; k < panels.size(); k++) {
                double w = avail * weights.get(k).get() / total;
                panels.get(k).resizeRelocate(Math.round(x), 0, Math.round(w), getHeight());
                x += w + gap;
            }
        }
    }
}
