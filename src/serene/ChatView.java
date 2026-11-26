package serene;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Chat screen for one companion.
 * Left: rail (home, switch companion, calm tools) + chat threads.
 * Middle: the open thread. Right: the companion's "stage" with the self-care corner.
 */
public final class ChatView extends StackPane {
    /** How many past messages the companion sees (8 turns = 16 messages). */
    private static final int MEMORY_MESSAGES = 16;
    private static final double COLUMN = 800;
    /** Letters per second when an offline reply types out. */
    private static final double TYPE_SPEED = 70;

    private final Companion companion;
    private final CompletableFuture<Boolean> ollamaReady;
    private final Consumer<Companion> onSwitch;
    private final Runnable onHome;
    private final Threads threads;
    private final Mind.Tracker tracker = new Mind.Tracker();

    private final BorderPane layout = new BorderPane();
    private final VBox messages = new VBox(18);
    private final ScrollPane scroll = new ScrollPane();
    private final TextField input = new TextField();
    private final Button sendBtn = new Button();
    private final VBox threadBox = new VBox(4);
    private final Label threadCount = new Label();
    private final Label threadTitle = new Label();
    private final Label withLabel = new Label();
    private final Label modelText = new Label();
    private final Circle modelDot = new Circle(4);
    private final Label stageStatus = new Label();
    private final Circle stageDot = new Circle(4);
    private final Label toast = new Label();
    private final Timeline modelBreath = Ui.breathe(modelDot);
    private final Timeline stageBreath = Ui.breathe(stageDot);
    private final Button lengthChip = new Button();
    private final VBox advisoryCard = new VBox(8);
    private final Label moodChip = new Label();
    private final VBox jarCard = new VBox(6);
    private final Button micBtn = new Button();
    private Calm calm;
    /** The safety judge (Ollama.JUDGE_MODEL) is loaded next to the companion model. */
    private volatile boolean judgeOn;
    private Voice.Recording recording;
    /** Ask for today's mood once per app run. */
    private static boolean askedMood;

    /** Ollama answered and the model is loaded. */
    private boolean ready;
    /** Ollama is unreachable: replies come from the gentle offline fallback. */
    private boolean offline;
    private boolean busy;
    private boolean disposed;
    private volatile boolean loading;
    private volatile Ollama.Handle current;
    private Node overlay;
    private Runnable overlayClosed;
    private SequentialTransition toastAnim;
    private Timeline typer;
    private Runnable typerDone;

    public ChatView(Companion companion, CompletableFuture<Boolean> ollamaReady,
                    Consumer<Companion> onSwitch, Runnable onHome) {
        this.companion = companion;
        this.ollamaReady = ollamaReady;
        this.onSwitch = onSwitch;
        this.onHome = onHome;
        this.threads = Threads.load(companion);
        setStyle(Ui.accentVars(companion));
        getStyleClass().add("chat-view");
        setMinWidth(0);
        calm = new Calm(new Calm.Host() {
            public void show(Region sheet, Runnable onClose) { showOverlay(sheet, onClose); }
            public void close() { closeOverlay(); }
            public HBox header(String title, String sub) { return ChatView.this.header(title, sub); }
            public void flash(String text) { ChatView.this.flash(text); }
            public Companion companion() { return ChatView.this.companion; }
        });

        // ---- backdrop: the companion's art, huge and blurred, under a tinted veil
        Node backdrop = Art.portrait(companion, 0.15, false);
        backdrop.setEffect(new GaussianBlur(63));
        backdrop.setOpacity(0.30);
        backdrop.setScaleX(1.2);
        backdrop.setScaleY(1.2);
        Region veil = new Region();
        veil.getStyleClass().add("chat-veil");
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);

        layout.setLeft(new HBox(buildRail(), buildDrawer()));
        layout.setCenter(buildCenter());
        layout.setRight(buildStage());

        toast.getStyleClass().add("toast");
        toast.setOpacity(0);
        toast.setMouseTransparent(true);
        StackPane.setAlignment(toast, Pos.TOP_CENTER);
        StackPane.setMargin(toast, new Insets(84, 0, 0, 0));

        getChildren().addAll(backdrop, veil, layout, toast);

        addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE && overlay != null) { closeOverlay(); e.consume(); }
        });

        showThread(threads.active(), false);
        refreshMood();
        loadModel();
        if (!askedMood && Journal.moodToday() == 0) {
            askedMood = true;
            PauseTransition p = new PauseTransition(Duration.millis(700));
            p.setOnFinished(e -> { if (!disposed && overlay == null) calm.checkIn(m -> moodPicked(m)); });
            p.play();
        }
    }

    private void moodPicked(int mood) {
        refreshMood();
        int streak = Journal.streak();
        flash("Thanks for checking in" + (streak > 1 ? " · " + streak + "-day streak ✦" : " ✦"));
        if (mood <= 2) showJarIfAny(true);
    }

    private void refreshMood() {
        int m = Journal.moodToday();
        moodChip.setText(m == 0 ? "How are you today?  →" : "Today  " + Journal.MOOD_FACES[m] + "  " + Journal.MOOD_WORDS[m]);
    }

    /** On a low day, offer one good moment from the gratitude jar on the stage. */
    private void showJarIfAny(boolean on) {
        Map<String, Object> g = on ? Journal.randomGood() : null;
        if (g == null) { jarCard.setVisible(false); jarCard.setManaged(false); return; }
        Label t = new Label("From your gratitude jar");
        t.getStyleClass().add("adv-title-calm");
        Label x = new Label("“" + g.get("text") + "”");
        x.getStyleClass().add("care-text");
        x.setWrapText(true);
        jarCard.getChildren().setAll(t, x);
        if (!jarCard.isVisible()) Ui.rise(jarCard, 10, 420, 0);
        jarCard.setVisible(true);
        jarCard.setManaged(true);
    }

    public Companion companion() { return companion; }

    // ================================================================ left: rail + drawer

    private Node buildRail() {
        Button home = Ui.iconButton(Ui.I_HOME, "Home");
        home.setOnAction(e -> onHome.run());

        VBox people = new VBox(14);
        people.setAlignment(Pos.TOP_CENTER);
        for (Companion o : Companion.ALL) {
            Node av = Main.avatar(o, 40);
            Label num = new Label(o.name());
            num.getStyleClass().add("rail-num");
            StackPane wrap = new StackPane(av);
            wrap.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            wrap.getStyleClass().add("rail-sis");
            wrap.setStyle(Ui.accentVars(o));
            if (o == companion) wrap.getStyleClass().add("rail-sis-active");
            VBox cell = new VBox(4, wrap, num);
            cell.setAlignment(Pos.CENTER);
            Tooltip.install(wrap, new Tooltip(o.name() + "  ·  " + o.tagline()));
            cell.setOnMouseClicked(e -> { if (o != companion) onSwitch.accept(o); });   // avatar or name (the name did nothing before)
            cell.setCursor(javafx.scene.Cursor.HAND);
            people.getChildren().add(cell);
        }

        Region div = new Region();
        div.getStyleClass().add("rail-div");
        Region push = new Region();
        VBox.setVgrow(push, Priority.ALWAYS);

        Button breathe = Ui.iconButton(Ui.I_HEART, "Calm corner: breathing, grounding, burn it, gratitude jar, sleep");
        breathe.setOnAction(e -> calm.corner(this::openSleep));
        Button journey = Ui.iconButton(Ui.I_HISTORY, "Your journey: moods and memories");
        journey.setOnAction(e -> calm.journey(this::refreshMood));
        Button help = Ui.iconButton(Ui.I_PHONE, "Campus counselor & 24/7 helplines");
        help.getStyleClass().add("icon-btn-help");
        help.setOnAction(e -> openHelplines(false));

        Label brand = new Label("SERENE");
        brand.getStyleClass().add("rail-brand");
        Region brandBox = new StackPane(brand);
        brandBox.setMinHeight(70);

        VBox rail = new VBox(16, home, div, people, push, breathe, journey, help, brandBox);
        rail.setAlignment(Pos.TOP_CENTER);
        rail.getStyleClass().add("rail");
        return rail;
    }

    private Node buildDrawer() {
        Label head = new Label("Chats");
        head.getStyleClass().add("drawer-title");
        threadCount.getStyleClass().add("drawer-count");
        HBox top = new HBox(8, head, threadCount);
        top.setAlignment(Pos.BASELINE_LEFT);

        Button newBtn = Ui.button(Ui.I_ADD, "New chat", "new-chat");
        newBtn.setMaxWidth(Double.MAX_VALUE);
        newBtn.setOnAction(e -> newThread());

        ScrollPane sp = new ScrollPane(threadBox);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.getStyleClass().add("clear-scroll");
        VBox.setVgrow(sp, Priority.ALWAYS);

        Button rename = Ui.button(Ui.I_EDIT, "Rename", "mini");
        rename.setOnAction(e -> renameThread());
        Button delete = Ui.button(Ui.I_DELETE, "Delete", "mini", "mini-danger");
        delete.setOnAction(e -> deleteThread());
        Button export = Ui.button(Ui.I_EXPORT, "Export", "mini");
        export.setOnAction(e -> exportThread());
        for (Button b : new Button[] {rename, delete, export}) {
            b.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(b, Priority.ALWAYS);
        }
        HBox foot = new HBox(6, rename, delete, export);

        Label privacy = new Label("Private · saved only on this computer");
        privacy.getStyleClass().add("drawer-note");

        VBox drawer = new VBox(14, top, newBtn, sp, foot, privacy);
        drawer.getStyleClass().add("drawer");
        return drawer;
    }

    private void refreshThreadList() {
        threadBox.getChildren().clear();
        List<Threads.ChatThread> all = threads.sorted();
        threadCount.setText(String.valueOf(all.size()));
        String activeId = threads.active().id;
        for (Threads.ChatThread t : all) {
            Label title = new Label(t.title);
            title.getStyleClass().add("thread-title");
            title.setMaxWidth(170);
            title.setMinWidth(0);
            Label when = new Label(Threads.ago(t.updated));
            when.getStyleClass().add("thread-when");
            when.setMinWidth(Region.USE_PREF_SIZE);
            HBox row1 = new HBox(6, title, Ui.grow(), when);
            row1.setAlignment(Pos.CENTER_LEFT);
            Label prev = new Label(Threads.preview(t));
            prev.getStyleClass().add("thread-preview");
            prev.setMaxWidth(210);
            VBox card = new VBox(3, row1, prev);
            card.getStyleClass().add("thread-card");
            if (t.id.equals(activeId)) card.getStyleClass().add("thread-card-active");
            card.setOnMouseClicked(e -> { if (!t.id.equals(threads.active().id)) switchThread(t); });
            threadBox.getChildren().add(card);
        }
        threadTitle.setText(threads.active().title);
        refreshSub();
    }

    private void refreshSub() {
        withLabel.setText("with " + companion.name() + (offline ? "  ·  offline replies" : "  ·  private & local"));
        lengthChip.setText("✦  " + Settings.length);
    }

    // ================================================================ middle

    private Node buildCenter() {
        threadTitle.getStyleClass().add("thread-heading");
        withLabel.getStyleClass().add("thread-sub");
        VBox titles = new VBox(1, threadTitle, withLabel);

        // reply length: click to cycle Concise -> Balanced -> Detailed
        lengthChip.getStyleClass().add("context-chip");
        lengthChip.setTooltip(new Tooltip("Reply length (click to change): Concise · Balanced · Detailed"));
        lengthChip.setOnAction(e -> {
            int i = Mind.LENGTHS.indexOf(Mind.length(Settings.length));
            Settings.length = Mind.LENGTHS.get((i + 1) % Mind.LENGTHS.size()).label();
            Settings.save();
            refreshSub();
            flash(Settings.length + " replies · " + Mind.length(Settings.length).instruction().split("\\(")[0].strip());
        });

        Button about = Ui.button(Ui.I_PERSON, "You", "toggle");
        about.setTooltip(new Tooltip("Tell your companion about yourself once; used in every chat"));
        about.setOnAction(e -> openAbout());
        Runnable paintAbout = () -> {
            about.getStyleClass().remove("toggle-on");
            if (!Settings.about.isBlank()) about.getStyleClass().add("toggle-on");
        };
        paintAbout.run();
        aboutPainter = paintAbout;

        Button voice = Ui.iconButton(Ui.I_VOLUME, null);
        Runnable paintVoice = () -> {
            voice.setGraphic(Ui.icon(Settings.voice ? Ui.I_VOLUME : Ui.I_MUTE));
            voice.getStyleClass().remove("icon-btn-on");
            if (Settings.voice) voice.getStyleClass().add("icon-btn-on");
        };
        paintVoice.run();
        voice.setTooltip(new Tooltip(companion.name() + " reads replies aloud (offline Windows voice)"));
        voice.setOnAction(e -> {
            Settings.voice = !Settings.voice;
            Settings.save();
            if (!Settings.voice) Voice.stop();
            paintVoice.run();
            flash(Settings.voice ? companion.name() + " will speak replies aloud" : "Voice off");
        });

        Button hist = Ui.iconButton(Ui.I_SEARCH, "Search all chats");
        hist.setOnAction(e -> openHistory());
        Button clear = Ui.iconButton(Ui.I_RESET, "Clear this chat");
        clear.setOnAction(e -> clearThread());

        modelDot.getStyleClass().addAll("dot", "dot-busy");
        modelText.getStyleClass().add("model-text");
        HBox model = new HBox(8, modelDot, modelText);
        model.setAlignment(Pos.CENTER);
        model.getStyleClass().addAll("glass-pill", "model-pill");
        Tooltip.install(model, new Tooltip("Click to choose the Ollama model"));
        model.setOnMouseClicked(e -> openModelPicker());

        for (Region r : new Region[] {lengthChip, about, voice, hist, clear, model}) r.setMinWidth(Region.USE_PREF_SIZE);
        titles.setMinWidth(120);
        HBox.setHgrow(titles, Priority.SOMETIMES);
        HBox topbar = new HBox(8, titles, Ui.grow(), lengthChip, about, voice, hist, clear, model);
        topbar.setAlignment(Pos.CENTER_LEFT);
        topbar.getStyleClass().add("topbar");

        messages.setMaxWidth(COLUMN);
        messages.setFillWidth(true);
        VBox column = new VBox(messages);
        column.setAlignment(Pos.TOP_CENTER);
        column.getStyleClass().add("column");
        scroll.setContent(column);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("clear-scroll");
        messages.heightProperty().addListener((o, a, b) -> scroll.setVvalue(1.0));
        VBox.setVgrow(scroll, Priority.ALWAYS);

        input.setPromptText("Tell " + companion.name() + " what's on your mind… (English or Tanglish)");
        input.getStyleClass().add("composer-input");
        input.setOnAction(e -> send());
        HBox.setHgrow(input, Priority.ALWAYS);
        sendBtn.setGraphic(Ui.icon(Ui.I_SEND));
        sendBtn.getStyleClass().add("send");
        sendBtn.setOnAction(e -> { if (busy) stop(); else send(); });
        sendBtn.setDisable(true);
        micBtn.setGraphic(Ui.icon(Ui.I_MIC));
        micBtn.getStyleClass().add("mic");
        micBtn.setTooltip(new Tooltip(Voice.hasWhisper() ? "Speak (Tamil or English) · click again to stop"
                : "Speak (English) · click again to stop"));
        micBtn.setOnAction(e -> toggleMic());
        HBox box = new HBox(8, input, micBtn, sendBtn);
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add("composer");
        box.setMaxWidth(COLUMN);
        input.focusedProperty().addListener((o, a, f) -> {
            if (f) box.getStyleClass().add("composer-focus"); else box.getStyleClass().remove("composer-focus");
        });
        Label hint = new Label("Enter to send  ·  " + companion.name() + " remembers the last 8 turns of this chat  ·  "
                + "not a doctor; in a crisis call Tele-MANAS 14416");
        hint.getStyleClass().add("composer-hint");
        VBox composer = new VBox(8, box, hint);
        composer.setAlignment(Pos.CENTER);
        composer.getStyleClass().add("composer-wrap");

        VBox main = new VBox(topbar, scroll, composer);

        Label mark = new Label(companion.glyph());
        mark.getStyleClass().add("watermark");
        mark.setMouseTransparent(true);
        StackPane.setAlignment(mark, Pos.CENTER_RIGHT);
        StackPane.setMargin(mark, new Insets(0, 30, 0, 0));

        return new StackPane(mark, main);
    }

    private Runnable aboutPainter = () -> {};

    // ================================================================ right: stage

    private Node buildStage() {
        Node art = Art.portrait(companion, 0.05, true);
        Region fade = new Region();
        fade.getStyleClass().add("stage-fade");

        Label num = new Label(companion.num());
        num.getStyleClass().add("stage-num");
        Label role = new Label(companion.role().toUpperCase());
        role.getStyleClass().add("stage-role");
        HBox numRow = new HBox(12, num, role);
        numRow.setAlignment(Pos.BASELINE_LEFT);
        Label name = new Label(companion.name());
        name.getStyleClass().add("stage-name");
        Label tag = new Label(companion.tagline());
        tag.getStyleClass().add("stage-tag");
        tag.setWrapText(true);
        stageDot.getStyleClass().addAll("dot", "dot-accent");
        stageStatus.getStyleClass().add("stage-status");
        HBox status = new HBox(8, stageDot, stageStatus);
        status.setAlignment(Pos.CENTER_LEFT);

        // ---- professional support advisory (shown only when the tracker sees prolonged distress)
        Label advTitle = new Label("A gentle note");
        advTitle.getStyleClass().add("adv-title");
        Label advText = new Label("You've been carrying a lot across these messages. Talking to the campus counselor "
                + "or a therapist could really help. You deserve that support.");
        advText.getStyleClass().add("adv-text");
        advText.setWrapText(true);
        Button advBtn = Ui.button(Ui.I_PHONE, "Counselor & helplines", "adv-btn");
        advBtn.setMaxWidth(Double.MAX_VALUE);
        advBtn.setOnAction(e -> openHelplines(false));
        advisoryCard.getChildren().setAll(advTitle, advText, advBtn);
        advisoryCard.getStyleClass().add("adv-card");
        advisoryCard.setVisible(false);
        advisoryCard.setManaged(false);

        // ---- self-care corner
        Label careTitle = new Label("Self-care space");
        careTitle.getStyleClass().add("care-title");
        Label careText = new Label("Take slow breaths. There is no pressure here.");
        careText.getStyleClass().add("care-text");
        careText.setWrapText(true);
        Button breath = Ui.button(Ui.I_HEART, "Calm corner", "care-btn");
        breath.setOnAction(e -> calm.corner(this::openSleep));
        Button help = Ui.button(Ui.I_PHONE, "Helplines", "care-btn");
        help.setOnAction(e -> openHelplines(false));
        for (Button b : new Button[] {breath, help}) { b.setMaxWidth(Double.MAX_VALUE); HBox.setHgrow(b, Priority.ALWAYS); }
        moodChip.getStyleClass().add("mood-chip");
        moodChip.setMaxWidth(Double.MAX_VALUE);
        moodChip.setOnMouseClicked(e -> calm.checkIn(this::moodPicked));
        Tooltip.install(moodChip, new Tooltip("Daily check-in · see your journey from the rail"));
        VBox care = new VBox(8, careTitle, careText, moodChip, new HBox(8, breath, help));
        care.getStyleClass().add("care-card");
        jarCard.getStyleClass().add("jar-card");
        jarCard.setVisible(false);
        jarCard.setManaged(false);

        VBox info = new VBox(4, numRow, name, tag, status, advisoryCard, jarCard, care);
        VBox.setMargin(status, new Insets(10, 0, 6, 0));
        VBox.setMargin(advisoryCard, new Insets(8, 0, 0, 0));
        VBox.setMargin(jarCard, new Insets(8, 0, 0, 0));
        VBox.setMargin(care, new Insets(10, 0, 0, 0));
        info.setPadding(new Insets(0, 24, 26, 26));
        info.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane.setAlignment(info, Pos.BOTTOM_LEFT);

        StackPane stage = new StackPane(art, fade, info);
        stage.getStyleClass().add("stage");
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(stage.widthProperty());
        clip.heightProperty().bind(stage.heightProperty());
        stage.setClip(clip);
        sceneProperty().addListener((o, a, sc) -> {
            stage.visibleProperty().unbind();
            if (sc != null) stage.visibleProperty().bind(sc.widthProperty().greaterThan(1180));
        });
        stage.managedProperty().bind(stage.visibleProperty());
        return stage;
    }

    private void setStageStatus(String text, boolean breathing) {
        stageStatus.setText(text);
        if (breathing) stageBreath.play(); else { stageBreath.stop(); stageDot.setOpacity(1); }
    }

    private void showAdvisory(boolean on) {
        if (on && !advisoryCard.isVisible()) Ui.rise(advisoryCard, 10, 420, 0);
        advisoryCard.setVisible(on);
        advisoryCard.setManaged(on);
    }

    // ================================================================ threads

    private void showThread(Threads.ChatThread t, boolean animate) {
        threads.setActive(t.id);
        threads.save();
        messages.getChildren().clear();
        tracker.reset();
        if (t.messages.isEmpty()) {
            Mind.Reply g = Mind.greeting(companion, Settings.about);
            addMsg(true, g.words(), Threads.shortTime(Threads.now()), g.action(), animate);
        } else {
            for (Map<String, Object> m : t.messages) {
                boolean user = Threads.isUser(m);
                if (user) tracker.read(String.valueOf(m.get("text")));
                addMsg(!user, String.valueOf(m.get("text")), Threads.shortTime(m.get("time")), m.get("action"), false);
            }
        }
        showAdvisory(tracker.advisory);
        refreshThreadList();
    }

    private void switchThread(Threads.ChatThread t) {
        if (busy) stop();
        maybeRemember(threads.active(), true);
        showThread(t, true);
    }

    private void newThread() {
        if (busy) stop();
        maybeRemember(threads.active(), true);
        if (threads.active().messages.isEmpty()) { input.requestFocus(); return; }
        Threads.ChatThread empty = threads.sorted().stream().filter(x -> x.messages.isEmpty()).findFirst().orElse(null);
        showThread(empty != null ? empty : threads.create(), true);
        flash("New chat · " + companion.name() + " only remembers this one");
        input.requestFocus();
    }

    private void renameThread() {
        Threads.ChatThread t = threads.active();
        TextInputDialog d = new TextInputDialog(t.title);
        d.setTitle("Rename chat");
        d.setHeaderText(null);
        d.setContentText("New name:");
        style(d);
        Optional<String> r = d.showAndWait();
        if (r.isPresent() && !r.get().isBlank()) {
            String v = r.get().strip();
            t.title = v.length() > 60 ? v.substring(0, 60) : v;
            threads.save();
            refreshThreadList();
            flash("Chat renamed");
        }
    }

    private void deleteThread() {
        Threads.ChatThread t = threads.active();
        if (!confirm("Delete chat", "Delete “" + t.title + "”? This cannot be undone.")) return;
        if (busy) stop();
        threads.delete(t.id);
        threads.save();
        showThread(threads.active(), true);
        flash("Chat deleted");
    }

    private void exportThread() {
        Threads.ChatThread t = threads.active();
        if (t.messages.isEmpty()) { flash("This chat is empty"); return; }
        FileChooser fc = new FileChooser();
        fc.setTitle("Export chat");
        String safe = ("Serene - " + companion.name() + " - " + t.title).replaceAll("[\\\\/:*?\"<>|…]", "").strip();
        fc.setInitialFileName(safe + ".txt");
        fc.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Text transcript", "*.txt"),
                new FileChooser.ExtensionFilter("Markdown", "*.md"),
                new FileChooser.ExtensionFilter("JSON", "*.json"));
        File f = fc.showSaveDialog(getScene().getWindow());
        if (f == null) return;
        try {
            String body = f.getName().toLowerCase().endsWith(".json") ? Json.pretty(t.messages) : threads.transcript(t);
            Files.writeString(f.toPath(), body, StandardCharsets.UTF_8);
            flash("Exported · " + f.getName());
        } catch (Exception ex) {
            flash("Export failed: " + ex.getMessage());
        }
    }

    private void clearThread() {
        Threads.ChatThread t = threads.active();
        if (t.messages.isEmpty()) return;
        if (!confirm("Clear chat", "Clear every message in “" + t.title + "”?\n"
                + companion.name() + " will forget this chat. Your other chats stay.")) return;
        if (busy) stop();
        t.messages.clear();
        t.title = Threads.NEW_TITLE;
        threads.save();
        showThread(t, true);
        flash("Chat cleared");
    }

    // ================================================================ model

    private void loadModel() {
        if (loading) return;
        loading = true;
        setReady(false, false, "waking up Ollama…", "dot-busy");
        Thread th = new Thread(() -> {
            try { loadModelNow(); } finally { loading = false; }
        }, "load-model");
        th.setDaemon(true);
        th.start();
    }

    private void loadModelNow() {
        boolean ok;
        try { ok = ollamaReady.get(); } catch (Exception e) { ok = false; }
        if (!ok && !disposed) ok = Ollama.ensureRunning();
        if (disposed) return;
        if (!ok) {
            Platform.runLater(() -> setReady(false, true, "offline · gentle replies", "dot-error"));
            return;
        }
        List<String> have = Ollama.models();
        if (have.isEmpty()) {
            Platform.runLater(() -> setReady(false, true, "no Ollama models · offline replies", "dot-error"));
            return;
        }
        String model = Main.resolveModel(have);
        Main.currentModel = model;
        Platform.runLater(() -> setReady(false, false, "loading Serene…", "dot-busy"));
        try {
            Ollama.load(model);
            if (disposed) return;
            if (Settings.guard) {
                Platform.runLater(() -> setReady(false, false, "loading safety check…", "dot-busy"));
                judgeOn = Ollama.loadJudge(model);
            }
            if (disposed) return;
            Platform.runLater(() -> setReady(true, false, judgeOn ? "Serene  ·  safety on" : "Serene ready", "dot-ok"));
        } catch (Exception e) {
            Platform.runLater(() -> setReady(false, true, "could not load Serene", "dot-error"));
        }
    }

    private void setReady(boolean r, boolean off, String text, String dotClass) {
        ready = r;
        offline = off;
        modelText.setText(text);
        modelDot.getStyleClass().removeAll("dot-busy", "dot-ok", "dot-error");
        modelDot.getStyleClass().add(dotClass);
        if ("dot-busy".equals(dotClass)) modelBreath.play(); else { modelBreath.stop(); modelDot.setOpacity(1); }
        sendBtn.setDisable(!canSend() && !busy);
        refreshSub();
        if (r || off) {
            setStageStatus(off ? "here with you (offline)" : "listening", false);
            if (overlay == null) input.requestFocus();   // don't steal the keyboard from an open popup
            if (off) flash("Ollama isn't reachable · " + companion.name() + " will use gentle offline replies");
        } else {
            setStageStatus(text, true);
        }
    }

    private boolean canSend() { return ready || offline; }

    /** Pick another installed model (saved for next time). */
    private void openModelPicker() {
        if (busy) { flash("Wait for the reply to finish first"); return; }
        Label title = new Label("Choose a model");
        title.getStyleClass().add("hist-title");
        Label sub = new Label("Both companions talk through it. Serene is the default.");
        sub.getStyleClass().add("setup-sub");
        VBox list = new VBox(8);
        Label loadingL = new Label("Asking Ollama…");
        loadingL.getStyleClass().add("hist-empty");
        list.getChildren().add(loadingL);
        Button retry = Ui.button(Ui.I_RESET, "Reconnect to Ollama", "mini");
        retry.setOnAction(e -> { closeOverlay(); loadModel(); });
        VBox sheet = sheet(header("Choose a model", sub.getText()), list, new HBox(retry));   // header has the close button
        sheet.setMaxWidth(560);
        // scrolls: with many Ollama models the list was taller than the window and pushed the title off-screen
        ScrollPane sp = new ScrollPane(sheet);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.getStyleClass().add("clear-scroll");
        sp.setMaxWidth(600);
        sp.setMaxHeight(Region.USE_PREF_SIZE);
        showOverlay(sp, null);

        Thread th = new Thread(() -> {
            List<String> have = Ollama.models();
            Platform.runLater(() -> {
                list.getChildren().clear();
                if (have.isEmpty()) {
                    loadingL.setText("No models found. Is Ollama running?");
                    list.getChildren().add(loadingL);
                    return;
                }
                for (String m : have) {
                    Label name = new Label(m);
                    name.getStyleClass().add("opt-title-small");
                    boolean on = m.equals(Main.currentModel);
                    Label state = new Label(on ? "in use" : "use  →");
                    state.getStyleClass().add("hist-open");
                    HBox row = new HBox(10, name, Ui.grow(), state);
                    row.setAlignment(Pos.CENTER_LEFT);
                    row.getStyleClass().add("opt-card");
                    if (on) row.getStyleClass().add("opt-selected");
                    row.setOnMouseClicked(e -> {
                        Settings.model = m;
                        Settings.save();
                        closeOverlay();
                        if (!m.equals(Main.currentModel)) {
                            String old = Main.currentModel;
                            Main.currentModel = m;
                            if (old != null) new Thread(() -> Ollama.unload(old), "unload").start();
                            loadModel();
                            flash("Model · " + m);
                        }
                    });
                    list.getChildren().add(row);
                }
            });
        }, "models");
        th.setDaemon(true);
        th.start();
    }

    // ================================================================ chatting

    /** System prompt + the last MEMORY_MESSAGES messages of the open chat. */
    private List<Map<String, Object>> memory(Threads.ChatThread t, String userText, String safetyHint) {
        List<Map<String, Object>> out = new ArrayList<>();
        out.add(msg("system", Mind.systemPrompt(companion, Mind.length(Settings.length), Settings.about,
                tracker.advisory, userText, Journal.moodToday(), Journal.memoryPrompt(t.id), safetyHint)));
        List<Map<String, Object>> src = t.messages;
        for (int k = Math.max(0, src.size() - MEMORY_MESSAGES); k < src.size(); k++) {
            Map<String, Object> m = src.get(k);
            boolean user = Threads.isUser(m);
            String text = String.valueOf(m.get("text"));
            Object act = m.get("action");
            if (!user && act != null) text = new Mind.Reply(String.valueOf(act), text).forMemory();
            out.add(msg(user ? "user" : "assistant", text));
        }
        return out;
    }

    private static Map<String, Object> msg(String role, String content) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("role", role);
        m.put("content", content);
        return m;
    }

    private void send() {
        String text = input.getText().strip();
        if (text.isEmpty() || busy) return;
        if (overlay != null) return;   // a popup is open: typing there must never send a chat message behind it
        if (!canSend()) {
            flash(companion.name() + " isn't ready yet · " + modelText.getText());
            return;
        }
        input.clear();

        Threads.ChatThread t = threads.active();
        if (t.messages.isEmpty()) messages.getChildren().clear(); // drop the greeting
        Map<String, Object> userMsg = threads.add(t, Threads.USER_ROLE, text, null);
        threads.save();
        refreshThreadList();
        addMsg(false, text, Threads.shortTime(userMsg.get("time")), null, true);

        Mind.Reading reading = tracker.read(text);
        Journal.noteConcerns(reading.concerns());
        showAdvisory(reading.advisory());
        if (tracker.calmness < 40) showJarIfAny(true);
        if (reading.crisis()) {
            PauseTransition p = new PauseTransition(Duration.millis(500));
            p.setOnFinished(e -> openHelplines(true));
            p.play();
        }

        Msg bot = addMsg(true, "", "", null, true);
        bot.typing(true);
        Mind.Length len = Mind.length(Settings.length);
        String model = Main.currentModel;
        boolean useModel = ready && !offline && model != null;
        // with the safety check on, a reply is only shown after it has been checked
        boolean guard = Settings.guard;
        boolean judge = guard && judgeOn;
        setBusy(true);

        Ollama.Handle h = new Ollama.Handle();
        current = h;
        Thread th = new Thread(() -> {
            String raw = "";
            List<Guard.Issue> caught = new ArrayList<>();
            boolean replaced = false;
            if (useModel) {
                String hint = null;
                for (int attempt = 0; attempt < 2 && !h.isCancelled(); attempt++) {
                    try {
                        List<Map<String, Object>> context = memory(t, text, hint);
                        Map<String, Object> opts = new LinkedHashMap<>();
                        opts.put("temperature", attempt == 0 ? len.temperature() : 0.6);
                        opts.put("num_predict", len.tokens());
                        StringBuilder sb = new StringBuilder();
                        raw = Ollama.chat(model, context, opts, tok -> {
                            Mind.Reply part = Mind.partial(sb.append(tok).toString());
                            if (!guard) Platform.runLater(() -> bot.live(part));
                        }, h);
                    } catch (Exception e) {
                        raw = "";
                    }
                    if (!guard || raw.isBlank() || h.isCancelled()) break;
                    String words = Mind.twoLine(raw, companion).words();
                    List<Guard.Issue> issues = new ArrayList<>(Guard.rules(words, reading.crisis()));
                    if (issues.isEmpty() && judge) {
                        Guard.Issue j = Guard.judge(text, words);
                        if (j != null) issues.add(j);
                    }
                    if (issues.isEmpty()) break;
                    caught.addAll(issues);
                    hint = Guard.hint(issues);
                    if (attempt == 1) { raw = ""; replaced = true; }   // still flagged: use the gentle reply
                }
            }
            boolean fallback = raw.isBlank() && !h.isCancelled();
            Mind.Reply reply = fallback
                    ? Mind.offline(companion, text, reading.concerns(), reading.crisis(), reading.advisory())
                    : Mind.twoLine(raw, companion);
            boolean nothing = h.isCancelled() && raw.isBlank();
            boolean typeOut = fallback || guard;
            boolean swapped = replaced;
            Platform.runLater(() -> {
                finish(t, bot, h, reply, typeOut, nothing);
                if (!caught.isEmpty() && !nothing) {
                    // what the safety check did: saved quietly in the chat file only
                    Map<String, Object> last = t.messages.get(t.messages.size() - 1);
                    Map<String, Object> chk = new LinkedHashMap<>();
                    chk.put("caught", Guard.codes(caught));
                    chk.put("replaced", swapped);
                    last.put("check", chk);
                    threads.save();
                }
            });
        }, "chat");
        th.setDaemon(true);
        th.start();
    }

    /** Writes a short private memory note for a chat in the background, if there's enough new in it. */
    private void maybeRemember(Threads.ChatThread t, boolean leaving) {
        String model = Main.currentModel;
        if (!ready || offline || model == null) return;
        int users = 0;
        for (Map<String, Object> m : t.messages) if (Threads.isUser(m)) users++;
        int done = Journal.rememberedUpto(t.id);
        int fresh = users - done;
        if (users < 2 || fresh <= 0 || (!leaving && fresh < 4)) return;
        StringBuilder tr = new StringBuilder();
        List<Map<String, Object>> src = t.messages;
        for (int k = Math.max(0, src.size() - 24); k < src.size(); k++) {
            Map<String, Object> m = src.get(k);
            tr.append(Threads.isUser(m) ? "USER: " : "COMPANION: ").append(m.get("text")).append('\n');
        }
        String id = t.id;
        int upto = users;
        Thread th = new Thread(() -> {
            String note = Guard.memoryNote(model, "Today is " + java.time.LocalDate.now().getDayOfWeek() + ", "
                    + java.time.LocalDate.now() + ".\nChat:\n" + tr);
            if (note != null) Journal.remember(id, companion, note, upto);
        }, "remember");
        th.setDaemon(true);
        th.start();
    }

    // ================================================================ voice input

    private void toggleMic() {
        if (recording == null) {
            try {
                Voice.stop();
                recording = Voice.record();
                micBtn.getStyleClass().add("mic-on");
                input.setPromptText("Listening… click the mic again when you're done");
            } catch (Exception e) {
                flash("Microphone not available: " + e.getMessage());
            }
            return;
        }
        Voice.Recording r = recording;
        recording = null;
        micBtn.getStyleClass().remove("mic-on");
        micBtn.setDisable(true);
        input.setPromptText("Understanding what you said…");
        Thread th = new Thread(() -> {
            String text;
            try { text = Voice.transcribe(r.stop()); } catch (Exception e) { text = ""; }
            String said = text;
            Platform.runLater(() -> {
                micBtn.setDisable(false);
                input.setPromptText("Tell " + companion.name() + " what's on your mind… (English or Tanglish)");
                if (said.isBlank()) { flash("Couldn't catch that · try again, a little closer to the mic"); return; }
                input.setText((input.getText().isBlank() ? "" : input.getText().strip() + " ") + said);
                input.requestFocus();
                input.positionCaret(input.getText().length());
            });
        }, "transcribe");
        th.setDaemon(true);
        th.start();
    }

    // ================================================================ sleep mode

    private void openSleep() {
        if (overlay != null) closeOverlay();
        if (busy) stop();
        StackPane full = new StackPane();
        full.getStyleClass().add("sleep-mode");
        overlay = full;
        overlayClosed = null;
        getChildren().add(full);
        FadeTransition f = new FadeTransition(Duration.millis(1200), full);
        full.setOpacity(0);
        f.setToValue(1);
        f.play();
        overlayClosed = calm.sleep(full, this::closeOverlay);
    }

    /** Shows and saves the final reply. Offline and checked replies type out gently. */
    private void finish(Threads.ChatThread t, Msg bot, Ollama.Handle h, Mind.Reply reply, boolean typeOut, boolean nothing) {
        if (current == h) current = null;
        bot.typing(false);
        if (nothing || disposed) {
            messages.getChildren().remove(bot.row);
            setBusy(false);
            if (nothing) flash("Stopped");
            return;
        }
        Map<String, Object> m = threads.add(t, Threads.BOT_ROLE, reply.words(), reply.action());
        threads.save();
        refreshThreadList();
        bot.time.setText(Threads.shortTime(m.get("time")));
        bot.setAction(reply.action());
        if (Settings.voice && !h.isCancelled()) Voice.speak(companion, reply.words(), 0);

        Runnable done = () -> {
            bot.body.setText(reply.words());
            typer = null;
            typerDone = null;
            setBusy(false);
            if (h.isCancelled()) flash("Stopped · what was said is kept");
            maybeRemember(t, false);
        };
        if (!typeOut) { done.run(); return; }
        Ui.rise(bot.action, 8, 380, 0);
        String words = reply.words();
        int n = words.length();
        double perChar = Math.min(1000.0 / TYPE_SPEED, 3500.0 / Math.max(1, n));
        Timeline tl = new Timeline();
        for (int k = 1; k <= n; k++) {
            String part = words.substring(0, k);
            tl.getKeyFrames().add(new KeyFrame(Duration.millis(450 + k * perChar), e -> bot.body.setText(part)));
        }
        tl.setOnFinished(e -> done.run());
        bot.body.setText("");
        typer = tl;
        typerDone = done;
        tl.play();
    }

    private void stop() {
        Ollama.Handle h = current;
        if (h != null) h.cancel();
        if (typer != null) {
            typer.stop();
            if (typerDone != null) typerDone.run();
        }
    }

    private void setBusy(boolean b) {
        busy = b;
        sendBtn.setGraphic(Ui.icon(b ? Ui.I_STOP : Ui.I_SEND));
        sendBtn.setTooltip(new Tooltip(b ? "Stop" : "Send"));
        if (b) sendBtn.getStyleClass().add("send-stop"); else sendBtn.getStyleClass().remove("send-stop");
        sendBtn.setDisable(!b && !canSend());
        if (b) setStageStatus("thinking…", true);
        else if (canSend()) setStageStatus(offline ? "here with you (offline)" : "listening", false);
        if (!b && overlay == null) input.requestFocus();
    }

    private void flash(String text) {
        toast.setText(text);
        if (toastAnim != null) toastAnim.stop();
        FadeTransition in = new FadeTransition(Duration.millis(180), toast);
        in.setToValue(1);
        FadeTransition out = new FadeTransition(Duration.millis(400), toast);
        out.setToValue(0);
        toastAnim = new SequentialTransition(in, new PauseTransition(Duration.millis(2600)), out);
        toastAnim.play();
    }

    /** Leaving this screen: stop any reply and save. The model stays loaded (both companions share it). */
    public void dispose() {
        maybeRemember(threads.active(), true);
        disposed = true;
        stop();
        Voice.stop();
        if (recording != null) { try { recording.stop(); } catch (Exception ignored) {} recording = null; }
        modelBreath.stop();
        stageBreath.stop();
        threads.save();
    }

    // ================================================================ messages

    /** One message on screen. Companion: line 1 = calm action (italic), line 2 = words. */
    private final class Msg {
        HBox row;
        VBox card;
        Label action;
        Label body;
        Label time;
        HBox dots;

        void setAction(String a) {
            boolean show = a != null && !a.isBlank();
            action.setText(show ? "✦  " + a : "");
            action.setVisible(show);
            action.setManaged(show);
        }

        void typing(boolean on) {
            if (dots == null) return;
            dots.setVisible(on);
            dots.setManaged(on);
            body.setVisible(!on);
            body.setManaged(!on);
        }

        /** Streaming: show the action and words as they arrive. */
        void live(Mind.Reply part) {
            if (!part.action().isBlank()) setAction(part.action());
            if (!part.words().isBlank()) {
                typing(false);
                body.setText(part.words() + "▌");
            }
        }
    }

    private Msg addMsg(boolean bot, String text, String time, Object action, boolean animate) {
        Msg m = new Msg();
        m.action = new Label();
        m.action.setWrapText(true);
        m.action.setMinHeight(Region.USE_PREF_SIZE);
        m.action.getStyleClass().add("action");
        m.body = new Label(text);
        m.body.setWrapText(true);
        m.body.setMinHeight(Region.USE_PREF_SIZE);
        m.body.getStyleClass().add(bot ? "her-text" : "my-text");
        m.time = new Label(time);
        m.time.getStyleClass().add("msg-time");

        if (bot) {
            m.dots = Ui.typingDots();
            m.dots.setVisible(false);
            m.dots.setManaged(false);
            m.card = new VBox(6, m.action, m.body, m.dots);
            m.card.getStyleClass().add("her-card");
            m.card.maxWidthProperty().bind(messages.widthProperty().multiply(0.84));
            Label name = new Label(companion.name());
            name.getStyleClass().add("her-name");
            HBox meta = new HBox(8, name, m.time);
            meta.setAlignment(Pos.BASELINE_LEFT);
            VBox col = new VBox(6, meta, m.card);
            m.row = new HBox(12, Main.avatar(companion, 34), col);
            m.row.setAlignment(Pos.TOP_LEFT);
        } else {
            m.card = new VBox(m.body);
            m.card.getStyleClass().add("my-card");
            m.card.maxWidthProperty().bind(messages.widthProperty().multiply(0.72));
            VBox col = new VBox(5, m.card, m.time);
            col.setAlignment(Pos.TOP_RIGHT);
            m.row = new HBox(col);
            m.row.setAlignment(Pos.TOP_RIGHT);
        }
        m.setAction(action == null ? null : String.valueOf(action));
        messages.getChildren().add(m.row);
        if (animate) Ui.rise(m.row, 16, 320, 0);
        return m;
    }

    // ================================================================ overlays

    private VBox sheet(Node... children) {
        VBox s = new VBox(16, children);
        s.getStyleClass().add("hist-sheet");
        s.setMaxHeight(Region.USE_PREF_SIZE);
        return s;
    }

    private HBox header(String title, String sub) {
        Label t = new Label(title);
        t.getStyleClass().add("hist-title");
        VBox titles = new VBox(2, t);
        if (sub != null) {
            Label s = new Label(sub);
            s.getStyleClass().add("setup-sub");
            s.setWrapText(true);
            titles.getChildren().add(s);
        }
        Button close = Ui.iconButton(Ui.I_CLOSE, "Close (Esc)");
        close.setOnAction(e -> closeOverlay());
        HBox head = new HBox(titles, Ui.grow(), close);
        head.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(titles, Priority.ALWAYS);
        return head;
    }

    private void showOverlay(Region sheet, Runnable onClose) {
        if (overlay != null) closeOverlay();
        StackPane o = new StackPane(sheet);
        o.getStyleClass().add("hist-overlay");
        // never taller than the window: tall sheets scroll instead of being cut off at the bottom
        if (sheet instanceof ScrollPane sp) sp.maxHeightProperty().bind(o.heightProperty().subtract(48));
        o.setOnMouseClicked(e -> { if (e.getTarget() == o) closeOverlay(); });
        layout.setEffect(new GaussianBlur(16));
        overlay = o;
        overlayClosed = onClose;
        getChildren().add(o);
        Ui.rise(sheet, 24, 300, 0);
        // keyboard goes to the popup's own text box (it stayed in the chat composer before)
        Platform.runLater(() -> {
            if (overlay != o) return;
            o.applyCss();   // builds the ScrollPane skin, so its content is really in the scene and can take focus
            o.layout();
            Node root = sheet instanceof ScrollPane sp ? sp.getContent() : sheet;   // ScrollPane content is not in its lookup yet
            for (Node n : root.lookupAll(".text-input"))
                if (n instanceof javafx.scene.control.TextInputControl t && t.isEditable() && t.isVisible()) { t.requestFocus(); return; }
            o.requestFocus();
        });
    }

    private void closeOverlay() {
        if (overlay != null) getChildren().remove(overlay);
        overlay = null;
        layout.setEffect(null);
        Runnable r = overlayClosed;
        overlayClosed = null;
        if (r != null) r.run();
        input.requestFocus();
    }

    /** "About you": a short profile sent (privately, locally) with every chat. */
    private void openAbout() {
        TextArea box = new TextArea(Settings.about);
        box.setWrapText(true);
        box.setPrefRowCount(8);
        box.setPromptText("e.g. I'm Priya, 2nd year CSE. Exams stress me out and I sleep late.\n"
                + "I like talking in Tanglish. Music and short walks help me calm down.");
        box.getStyleClass().add("setup-area");
        Label note = new Label("Your name or nickname, college year/branch, what's been stressing you, your preferred "
                + "language (English / Tanglish) and what helps you cope. Stored only in this app's history folder.");
        note.getStyleClass().add("setup-note");
        note.setWrapText(true);
        Button save = Ui.button(Ui.I_HEART, "Save", "new-chat");
        Button wipe = Ui.button(Ui.I_DELETE, "Forget it", "mini", "mini-danger");
        HBox buttons = new HBox(10, save, wipe);
        buttons.setAlignment(Pos.CENTER_LEFT);
        save.setOnAction(e -> {
            Settings.about = box.getText().strip();
            Settings.save();
            aboutPainter.run();
            closeOverlay();
            flash(Settings.about.isEmpty() ? "Profile cleared" : "Saved · both companions will keep this in mind");
        });
        wipe.setOnAction(e -> box.clear());
        VBox s = sheet(header("About you", "Tell your companion about yourself once. It remembers this in every chat."),
                box, note, buttons);
        s.setMaxWidth(640);
        showOverlay(s, null);
        box.requestFocus();
    }

    /** Campus counselor + national 24/7 helplines. */
    private void openHelplines(boolean crisis) {
        VBox campus = new VBox(4);
        campus.getStyleClass().add("help-card");
        Label ct = new Label(Mind.CAMPUS_NAME);
        ct.getStyleClass().add("help-name");
        campus.getChildren().addAll(ct,
                helpLine("Location", Mind.CAMPUS_LOCATION), helpLine("Hours", Mind.CAMPUS_HOURS),
                helpLine("Contact", Mind.CAMPUS_CONTACT));
        Label conf = new Label(Mind.CAMPUS_NOTE);
        conf.getStyleClass().add("setup-note");
        campus.getChildren().add(conf);

        VBox lines = new VBox(8);
        for (Mind.Helpline l : Mind.HELPLINES) {
            Label n = new Label(l.name());
            n.getStyleClass().add("help-name");
            Label num = new Label(l.number());
            num.getStyleClass().add("help-number");
            Label d = new Label(l.desc());
            d.getStyleClass().add("setup-note");
            HBox row = new HBox(12, new VBox(2, n, d), Ui.grow(), num);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("help-card");
            lines.getChildren().add(row);
        }
        Label nat = new Label("VERIFIED NATIONAL 24/7 HELPLINES");
        nat.getStyleClass().add("setup-label");
        Label cam = new Label("CAMPUS COUNSELING");
        cam.getStyleClass().add("setup-label");

        VBox s = sheet(header(crisis ? "You are not alone" : "Support directory",
                        crisis ? "What you're feeling matters, and you deserve support right now. "
                                + "Please call one of these, free and confidential, any time of day."
                                : "Confidential support, available 24 hours a day, 7 days a week."),
                cam, campus, nat, lines);
        if (crisis) s.getStyleClass().add("crisis-sheet");
        s.setMaxWidth(700);
        ScrollPane sp = new ScrollPane(s);
        sp.setFitToWidth(true);
        sp.getStyleClass().add("clear-scroll");
        sp.setMaxWidth(740);
        sp.setMaxHeight(Region.USE_PREF_SIZE);
        showOverlay(sp, null);
    }

    private Label helpLine(String k, String v) {
        Label l = new Label(k + ":  " + v);
        l.getStyleClass().add("help-line");
        return l;
    }

    /** Search across all of this companion's chats; click one to open it. */
    private void openHistory() {
        TextField search = new TextField();
        search.setPromptText("Type a word…");
        search.getStyleClass().add("hist-search");
        HBox.setHgrow(search, Priority.ALWAYS);
        HBox searchBox = new HBox(10, Ui.icon(Ui.I_SEARCH), search);
        searchBox.setAlignment(Pos.CENTER_LEFT);
        searchBox.getStyleClass().add("hist-search-box");

        Button wipe = Ui.button(Ui.I_DELETE, "Delete all chats", "mini", "mini-danger");
        Label count = new Label();
        count.getStyleClass().add("hist-count");
        HBox tools = new HBox(10, count, Ui.grow(), wipe);
        tools.setAlignment(Pos.CENTER_LEFT);

        VBox list = new VBox(14);
        ScrollPane sp = new ScrollPane(list);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.getStyleClass().add("clear-scroll");
        VBox.setVgrow(sp, Priority.ALWAYS);

        Runnable populate = () -> fillHistory(list, count, search.getText().strip().toLowerCase());
        search.textProperty().addListener((o, a, b) -> populate.run());
        wipe.setOnAction(e -> {
            if (!confirm("Delete all chats", "Permanently delete every chat with " + companion.name() + "?")) return;
            if (busy) stop();
            threads.deleteAll();
            threads.save();
            showThread(threads.active(), false);
            populate.run();
            flash("All chats deleted");
        });

        VBox s = new VBox(16, header("Search " + companion.name() + "'s chats", null), searchBox, tools, sp);
        s.getStyleClass().add("hist-sheet");
        s.setMaxWidth(880);
        showOverlay(s, null);
        populate.run();
        search.requestFocus();
    }

    private void fillHistory(VBox list, Label count, String query) {
        list.getChildren().clear();
        int shownThreads = 0;
        int hits = 0;
        for (Threads.ChatThread t : threads.sorted()) {
            List<Map<String, Object>> shown = new ArrayList<>();
            boolean titleHit = query.isEmpty() || t.title.toLowerCase().contains(query);
            for (Map<String, Object> m : t.messages) {
                if (titleHit || String.valueOf(m.get("text")).toLowerCase().contains(query)) shown.add(m);
            }
            if (t.messages.isEmpty() || (!titleHit && shown.isEmpty())) continue;
            shownThreads++;
            hits += shown.size();

            Label tt = new Label(t.title);
            tt.getStyleClass().add("hist-thread-title");
            Label when = new Label(t.updated + "  ·  " + t.messages.size() + " messages");
            when.getStyleClass().add("hist-thread-when");
            Label open = new Label("Open  →");
            open.getStyleClass().add("hist-open");
            HBox head = new HBox(10, new VBox(2, tt, when), Ui.grow(), open);
            head.setAlignment(Pos.CENTER_LEFT);

            VBox lines = new VBox(8);
            int limit = query.isEmpty() ? 4 : 50;
            for (int k = 0; k < shown.size() && k < limit; k++) {
                Map<String, Object> m = shown.get(k);
                boolean bot = !Threads.isUser(m);
                Label who = new Label(bot ? companion.name() : "You");
                who.getStyleClass().add(bot ? "hist-who-her" : "hist-who-me");
                who.setMinWidth(64);
                Label body = new Label(String.valueOf(m.get("text")));
                body.setWrapText(true);
                body.getStyleClass().add("hist-text");
                lines.getChildren().add(new HBox(10, who, body));
            }
            if (shown.size() > limit) {
                Label more = new Label("+ " + (shown.size() - limit) + " more");
                more.getStyleClass().add("hist-thread-when");
                lines.getChildren().add(more);
            }
            VBox card = new VBox(12, head, lines);
            card.getStyleClass().add("hist-card");
            card.setOnMouseClicked(e -> { closeOverlay(); switchThread(t); });
            list.getChildren().add(card);
        }
        if (shownThreads == 0) {
            Label none = new Label(query.isEmpty() ? "No chats yet." : "Nothing found for “" + query + "”.");
            none.getStyleClass().add("hist-empty");
            list.getChildren().add(none);
        }
        count.setText(query.isEmpty() ? shownThreads + " chats" : hits + " matching messages in " + shownThreads + " chats");
    }

    // ================================================================ dialogs

    private boolean confirm(String title, String text) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, text, ButtonType.YES, ButtonType.NO);
        a.setTitle(title);
        a.setHeaderText(null);
        a.setGraphic(null);
        style(a);
        return a.showAndWait().orElse(ButtonType.NO) == ButtonType.YES;
    }

    private void style(Dialog<?> d) {
        d.initOwner(getScene().getWindow());
        d.getDialogPane().getStylesheets().add(Main.css());
        d.getDialogPane().setStyle(Ui.accentVars(companion));
        d.getDialogPane().getStyleClass().add("serene-dialog");
    }
}
