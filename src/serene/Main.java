package serene;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** App shell: swaps between the home screen and a companion's chat. */
public final class Main extends Application {

    /** App folder (run.bat starts the app from there). */
    public static final Path HOME =
            Path.of(System.getProperty("serene.home", System.getProperty("user.dir")));

    private static final Map<String, Image> IMAGES = new HashMap<>();

    /** Starts (or finds) Ollama in the background as soon as the app opens. */
    private final CompletableFuture<Boolean> ollama =
            CompletableFuture.supplyAsync(Ollama::ensureRunning);

    private final StackPane content = new StackPane();
    private ChatView chat;

    public static void main(String[] args) { launch(args); }

    @Override
    public void start(Stage stage) {
        Settings.load();
        Journal.load();
        content.getStyleClass().add("app-root");
        Scene scene = new Scene(content, 1320, 820);
        scene.setFill(javafx.scene.paint.Color.web("#070b14"));
        scene.getStylesheets().add(css());
        stage.setScene(scene);
        Path icon = HOME.resolve("assets").resolve("app.png");
        if (Files.isRegularFile(icon)) stage.getIcons().add(new Image(icon.toUri().toString()));
        stage.setTitle("Serene Mind AI — your mental wellness companion");
        stage.setMinWidth(1000);
        stage.setMinHeight(660);
        stage.setOnCloseRequest(e -> shutdown());
        applyTimeOfDay();
        javafx.animation.Timeline tod = new javafx.animation.Timeline(
                new javafx.animation.KeyFrame(javafx.util.Duration.minutes(5), e -> applyTimeOfDay()));
        tod.setCycleCount(javafx.animation.Animation.INDEFINITE);
        tod.play();
        showHome();
        stage.show();
    }

    /** The whole app's mood follows the clock: fresh morning, clear day, warm evening, deep quiet night. */
    private void applyTimeOfDay() {
        int h = java.time.LocalTime.now().getHour();
        String tod = Boolean.getBoolean("serene.night") ? "tod-night"
                : h >= 5 && h < 12 ? "tod-morning" : h >= 12 && h < 17 ? "tod-day" : h >= 17 && h < 22 ? "tod-evening" : "tod-night";
        content.getStyleClass().removeAll("tod-morning", "tod-day", "tod-evening", "tod-night");
        content.getStyleClass().add(tod);
    }

    // ------------------------------------------------------------ screens

    void showHome() {
        closeChat();
        content.getChildren().setAll(new HomeView(this::openChat, ollama));
    }

    void openChat(Companion c) {
        if (chat != null && chat.companion() == c) return;
        closeChat();
        chat = new ChatView(c, ollama, this::openChat, this::showHome);
        content.getChildren().setAll(chat);
        Ui.rise(chat, 0, 380, 0);
    }

    private void closeChat() {
        if (chat != null) {
            chat.dispose();
            chat = null;
        }
    }

    private void shutdown() {
        String model = currentModel;
        closeChat();
        Settings.save();
        // free the model's memory unless we started Ollama ourselves (stopping it frees everything)
        if (model != null && !Ollama.startedByUs()) Ollama.unload(model);
        Ollama.stopIfStartedByUs();
        Platform.exit();
        System.exit(0);
    }

    // ------------------------------------------------------------ model

    /** The model both companions talk through (resolved once Ollama answers). */
    static volatile String currentModel;

    /** Settings.model if installed, else the first "stheno" model, else the first model. */
    static String resolveModel(List<String> have) {
        String want = Settings.model;
        if (want != null && !want.isBlank()) {
            for (String m : have) if (m.equalsIgnoreCase(want) || m.equalsIgnoreCase(want + ":latest")) return m;
        }
        // the fine-tuned Serene model first, then plain Stheno
        for (String m : have) if (m.toLowerCase().startsWith("serene_ryuu")) return m;
        return Ollama.pickPreferred(have, Ollama.DEFAULT_MODEL_KEYWORD);
    }

    // ------------------------------------------------------------ shared helpers

    public static String css() {
        return HOME.resolve("assets").resolve("style.css").toUri().toString();
    }

    /** assets/images/<companion>.png (or .jpg/.jpeg/.gif/.bmp). Null if there is none. */
    public static Image image(Companion c) {
        if (IMAGES.containsKey(c.key())) return IMAGES.get(c.key());
        Image img = null;
        for (String ext : new String[] {".png", ".jpg", ".jpeg", ".gif", ".bmp"}) {
            Path p = HOME.resolve("assets").resolve("images").resolve(c.key() + ext);
            if (Files.isRegularFile(p)) {
                img = new Image(p.toUri().toString(), 1100, 0, true, true);
                if (img.isError()) img = null; else break;
            }
        }
        IMAGES.put(c.key(), img);
        return img;
    }

    /** Round avatar (falls back to the companion's Tamil letter on its colour). */
    public static Node avatar(Companion c, double size) {
        StackPane box = new StackPane();
        box.setMinSize(size, size);
        box.setMaxSize(size, size);
        box.setPrefSize(size, size);
        box.setStyle(Ui.accentVars(c));
        Image img = image(c);
        if (img == null) {
            Label k = new Label(c.glyph());
            k.getStyleClass().add("avatar-glyph");
            k.setStyle("-fx-font-size: " + Math.round(size * 0.46) + "px;");
            box.getChildren().add(k);
            box.getStyleClass().add("avatar-fallback");
            return box;
        }
        ImageView iv = new ImageView(img);
        iv.setSmooth(true);
        double side = Math.min(img.getWidth(), img.getHeight()) * 0.56;
        double y = Math.min(img.getHeight() * 0.10, img.getHeight() - side);
        iv.setViewport(new javafx.geometry.Rectangle2D((img.getWidth() - side) / 2, y, side, side));
        iv.setFitWidth(size);
        iv.setFitHeight(size);
        iv.setClip(new Circle(size / 2, size / 2, size / 2));
        box.getChildren().add(iv);
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add("avatar");
        return box;
    }
}
