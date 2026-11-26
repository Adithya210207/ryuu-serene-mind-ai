package serene;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.CubicCurveTo;
import javafx.scene.shape.Line;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.IntConsumer;

/**
 * The calm tools and journal screens, shown as overlays on the chat screen:
 * mood check-in, "your journey" timeline + memories, calm corner (4-7-8, box breathing,
 * 5-4-3-2-1 grounding, body scan), write-it-and-burn-it, gratitude jar and sleep mode.
 */
public final class Calm {

    /** What the chat screen lends us to show overlays. */
    public interface Host {
        void show(Region sheet, Runnable onClose);
        void close();
        HBox header(String title, String sub);
        void flash(String text);
        Companion companion();
    }

    private final Host host;
    private static final Random RNG = new Random();

    public Calm(Host host) { this.host = host; }

    private static VBox sheet(double maxWidth, Node... children) {
        VBox s = new VBox(16, children);
        s.getStyleClass().add("hist-sheet");
        s.setMaxHeight(Region.USE_PREF_SIZE);
        s.setMaxWidth(maxWidth);
        return s;
    }

    private static ScrollPane scroller(VBox s) {
        ScrollPane sp = new ScrollPane(s);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.getStyleClass().add("clear-scroll");
        sp.setMaxWidth(s.getMaxWidth() + 40);
        sp.setMaxHeight(Region.USE_PREF_SIZE);
        return sp;
    }

    private static Label label(String text, String cls) {
        Label l = new Label(text);
        l.getStyleClass().add(cls);
        l.setWrapText(true);
        return l;
    }

    // ================================================================ mood check-in

    /** "How are you feeling today?" onPicked gets 1..5 after it is saved. */
    public void checkIn(IntConsumer onPicked) {
        HBox faces = new HBox(12);
        faces.setAlignment(Pos.CENTER);
        TextField note = new TextField();
        note.setPromptText("Want to add a word about it? (optional)");
        note.getStyleClass().add("setup-field");
        int now = Journal.moodToday();
        for (int k = 5; k >= 1; k--) {
            int mood = k;
            Label face = label(Journal.MOOD_FACES[k], "mood-face");
            face.setStyle("-fx-text-fill: " + Journal.MOOD_COLORS[k] + ";");
            Label word = label(Journal.MOOD_WORDS[k], "mood-word");
            VBox card = new VBox(4, face, word);
            card.setAlignment(Pos.CENTER);
            card.getStyleClass().add("mood-card");
            card.setStyle("-mood: " + Journal.MOOD_COLORS[k] + ";");
            if (k == now) card.getStyleClass().add("mood-card-on");
            card.setOnMouseClicked(e -> {
                Journal.setMood(mood, note.getText());
                host.close();
                onPicked.accept(mood);
            });
            HBox.setHgrow(card, Priority.ALWAYS);
            card.setMaxWidth(Double.MAX_VALUE);
            faces.getChildren().add(card);
        }
        Button skip = Ui.button(null, "Not today", "mini");
        skip.setOnAction(e -> host.close());
        int streak = Journal.streak();
        Label s = label(streak > 0 ? "✦ " + streak + "-day check-in streak" : "One tap a day. It helps you notice your own patterns.", "setup-note");
        HBox foot = new HBox(10, s, Ui.grow(), skip);
        foot.setAlignment(Pos.CENTER_LEFT);
        host.show(sheet(680, host.header("How are you feeling today?",
                greeting() + ". Just for you; " + host.companion().name() + " will keep it in mind gently."), faces, note, foot), null);
    }

    static String greeting() {
        int h = java.time.LocalTime.now().getHour();
        return h < 5 ? "Hey, still up" : h < 12 ? "Good morning" : h < 17 ? "Good afternoon" : h < 22 ? "Good evening" : "Hey";
    }

    // ================================================================ your journey

    /** Mood over the last 14 days, what came up, and what the companions remember. */
    public void journey(Runnable changed) {
        LocalDate today = LocalDate.now();
        int days = 14;
        double w = 620, h = 190, padL = 30, padR = 14, top = 16, bottom = 58;
        Pane chart = new Pane();
        chart.setPrefSize(w, h);
        chart.setMinSize(w, h);
        chart.setMaxSize(w, h);
        // mood guide lines
        for (int m = 1; m <= 5; m++) {
            double y = top + (5 - m) * (h - top - bottom) / 4;
            Line l = new Line(padL, y, w - padR, y);
            l.getStyleClass().add("chart-grid");
            Label lab = label(Journal.MOOD_FACES[m], "chart-face");
            lab.setStyle("-fx-text-fill: " + Journal.MOOD_COLORS[m] + ";");
            lab.relocate(2, y - 10);
            chart.getChildren().addAll(l, lab);
        }
        double step = (w - padL - padR) / (days - 1);
        List<double[]> pts = new ArrayList<>();
        for (int d = 0; d < days; d++) {
            LocalDate date = today.minusDays(days - 1 - d);
            double x = padL + d * step;
            int mood = Journal.moodOn(date.toString());
            Label day = label(date.format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)).substring(0, 2)
                    + "\n" + date.getDayOfMonth(), "chart-day");
            day.setStyle(date.equals(today) ? "-fx-text-fill: -accent;" : "");
            day.setMinWidth(30);
            day.setAlignment(Pos.CENTER);
            day.relocate(x - 15, h - bottom + 8);
            chart.getChildren().add(day);
            List<String> tags = Journal.tagsOn(date.toString());
            if (!tags.isEmpty()) {
                Circle t = new Circle(x, h - bottom + 48, 3.2);
                t.getStyleClass().add("chart-tag-dot");
                javafx.scene.control.Tooltip.install(t, new javafx.scene.control.Tooltip(String.join(", ", tags)));
                chart.getChildren().add(t);
            }
            if (mood > 0) pts.add(new double[] {x, top + (5 - mood) * (h - top - bottom) / 4, mood});
        }
        if (pts.size() >= 2) {
            Path line = new Path(new MoveTo(pts.get(0)[0], pts.get(0)[1]));
            for (int k = 1; k < pts.size(); k++) {
                double[] a = pts.get(k - 1), b = pts.get(k);
                double mx = (a[0] + b[0]) / 2;
                line.getElements().add(new CubicCurveTo(mx, a[1], mx, b[1], b[0], b[1]));
            }
            line.getStyleClass().add("chart-line");
            chart.getChildren().add(line);
        }
        for (double[] p : pts) {
            Circle c = new Circle(p[0], p[1], 6);
            c.setFill(Color.web(Journal.MOOD_COLORS[(int) p[2]]));
            c.getStyleClass().add("chart-dot");
            javafx.scene.control.Tooltip.install(c, new javafx.scene.control.Tooltip(Journal.MOOD_WORDS[(int) p[2]]));
            chart.getChildren().add(c);
        }
        StackPane chartBox = new StackPane(chart);
        chartBox.getStyleClass().add("chart-box");
        if (pts.isEmpty()) {
            Label none = label("No check-ins yet. Tap “How are you today?” and your line starts here.", "hist-empty");
            chartBox.getChildren().add(none);
        }

        // ---- this week in words
        double thisWeek = avg(today, 0), lastWeek = avg(today, 7);
        String trend = thisWeek == 0 ? "Check in a few days to see your week."
                : lastWeek == 0 ? "This week you've felt mostly " + Journal.MOOD_WORDS[(int) Math.round(thisWeek)].toLowerCase() + "."
                : thisWeek > lastWeek + 0.3 ? "This week feels lighter than last week. That's worth noticing."
                : thisWeek < lastWeek - 0.3 ? "This week has felt heavier than last week. Be extra gentle with yourself."
                : "This week has been about the same as last week.";
        java.util.Map<String, Integer> topicCount = new java.util.LinkedHashMap<>();
        for (int d = 0; d < 7; d++) for (String t : Journal.tagsOn(today.minusDays(d).toString())) topicCount.merge(t, 1, Integer::sum);
        String topic = topicCount.entrySet().stream().max(java.util.Map.Entry.comparingByValue())
                .map(e -> "  What came up most: " + e.getKey() + ".").orElse("");
        Label summary = label(trend + topic, "journey-summary");
        int streak = Journal.streak();
        Label streakL = label(streak + "", "journey-streak");
        Label streakW = label(streak == 1 ? "day streak" : "day streak", "setup-note");
        streakW.setWrapText(false);
        streakW.setMinWidth(Region.USE_PREF_SIZE);
        Button checkin = Ui.button(Ui.I_HEART, Journal.moodToday() == 0 ? "How are you today?" : "Change today's mood", "care-btn");
        checkin.setOnAction(e -> checkIn(m -> { if (changed != null) changed.run(); journey(changed); }));
        checkin.setMinWidth(Region.USE_PREF_SIZE);
        summary.setMinWidth(0);
        VBox streakBox = new VBox(-6, streakL, streakW);
        streakBox.setMinWidth(Region.USE_PREF_SIZE);
        HBox stats = new HBox(14, streakBox, summary, checkin);
        stats.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(summary, Priority.ALWAYS);

        // ---- memories
        Label memL = label("WHAT YOUR COMPANIONS REMEMBER", "setup-label");
        VBox mems = new VBox(8);
        List<Map<String, Object>> all = Journal.memories();
        for (int k = all.size() - 1; k >= 0; k--) {
            Map<String, Object> m = all.get(k);
            String who = "alpha".equals(m.get("companion")) ? "Alpha" : "Steffy";
            Label meta = label(who + " · " + Journal.when(String.valueOf(m.get("date"))), "hist-thread-when");
            Label text = label(String.valueOf(m.get("text")), "hist-text");
            Button forget = Ui.iconButton(Ui.I_DELETE, "Forget this");
            forget.setOnAction(e -> { Journal.forget(String.valueOf(m.get("thread"))); journey(changed); });
            VBox col = new VBox(2, meta, text);
            HBox.setHgrow(col, Priority.ALWAYS);
            HBox row = new HBox(10, col, forget);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("help-card");
            mems.getChildren().add(row);
        }
        if (all.isEmpty()) mems.getChildren().add(label("Nothing yet. After a few messages, short private notes appear here "
                + "so Alpha and Steffy can ask how things went. You can forget any of them.", "setup-note"));
        Button forgetAll = Ui.button(Ui.I_DELETE, "Forget everything", "mini", "mini-danger");
        forgetAll.setOnAction(e -> { Journal.forgetAll(); journey(changed); host.flash("All memories forgotten"); });
        HBox memHead = new HBox(memL, Ui.grow(), forgetAll);
        memHead.setAlignment(Pos.CENTER_LEFT);
        forgetAll.setVisible(!all.isEmpty());

        VBox s = sheet(720, host.header("Your journey", "The last 14 days, private to this computer."),
                chartBox, stats, memHead, mems);
        host.show(scroller(s), null);
    }

    /** Average mood over 7 days starting `from` days ago (0 = none). */
    private static double avg(LocalDate today, int from) {
        int sum = 0, n = 0;
        for (int d = from; d < from + 7; d++) {
            int m = Journal.moodOn(today.minusDays(d).toString());
            if (m > 0) { sum += m; n++; }
        }
        return n == 0 ? 0 : (double) sum / n;
    }

    // ================================================================ calm corner

    public void corner(Runnable sleep) {
        FlowPane grid = new FlowPane(12, 12);
        grid.setPrefWrapLength(640);
        grid.getChildren().addAll(
                tool("4-7-8 breathing", "In 4, hold 7, out 8. Slows a racing mind.", () -> breathe(false)),
                tool("Box breathing", "In 4, hold 4, out 4, hold 4. Steady before an exam.", () -> breathe(true)),
                tool("5-4-3-2-1", "Ground yourself through your senses when panic rises.", this::grounding),
                tool("Body scan", "Two quiet minutes, head to toe. Let the tension go.", this::bodyScan),
                tool("Write it, burn it", "Type what's heavy, then watch it turn to ash. Nothing is saved.", this::burn),
                tool("Gratitude jar", "Keep small good moments; pull one out on a low day.", this::jar),
                tool("Sleep mode", host.companion().name() + " talks you gently towards sleep.", sleep));
        host.show(sheet(700, host.header("Calm corner", "Pick whatever feels right. There's no wrong choice."), grid), null);
    }

    private Node tool(String title, String text, Runnable open) {
        VBox card = new VBox(6, label(title, "opt-title"), label(text, "opt-text"));
        card.getStyleClass().add("opt-card");
        card.setPrefWidth(204);
        card.setMinHeight(118);
        card.setOnMouseClicked(e -> open.run());
        return card;
    }

    // ---- breathing (4-7-8 or box)

    private record Phase(String name, int secs, double radius, String css, String tip) {}

    public void breathe(boolean box) {
        List<Phase> phases = box
                ? List.of(new Phase("Inhale", 4, 118, "breath-in", "Breathe in slowly…"),
                          new Phase("Hold", 4, 118, "breath-hold", "Hold, nice and still…"),
                          new Phase("Exhale", 4, 60, "breath-out", "Breathe out slowly…"),
                          new Phase("Hold", 4, 60, "breath-hold", "Rest at the bottom…"))
                : List.of(new Phase("Inhale", 4, 118, "breath-in", "Slowly breathe in through your nose…"),
                          new Phase("Hold", 7, 118, "breath-hold", "Gently hold your breath…"),
                          new Phase("Exhale", 8, 60, "breath-out", "Slowly, completely breathe out through your mouth…"));
        Circle orb = new Circle(60);
        orb.getStyleClass().add("breath-orb");
        Circle halo = new Circle(130);
        halo.getStyleClass().add("breath-halo");
        Label phase = label(phases.get(0).name(), "breath-phase");
        Label count = label(String.valueOf(phases.get(0).secs()), "breath-count");
        VBox centre = new VBox(-4, phase, count);
        centre.setAlignment(Pos.CENTER);
        StackPane stage = new StackPane(halo, orb, centre);
        stage.setMinSize(300, 300);
        stage.setMaxSize(300, 300);
        Label guide = label(phases.get(0).tip(), "breath-guide");
        Label cycles = label("cycle 1", "hist-count");
        Button done = Ui.button(Ui.I_HEART, "I feel calmer", "new-chat");
        done.setOnAction(e -> host.close());
        VBox body = new VBox(18, stage, guide, cycles, done);
        body.setAlignment(Pos.CENTER);

        int[] st = {0, phases.get(0).secs(), 1};
        Timeline grow = new Timeline();
        Runnable animate = () -> {
            Phase p = phases.get(st[0]);
            grow.stop();
            grow.getKeyFrames().setAll(new KeyFrame(Duration.seconds(p.secs()),
                    new KeyValue(orb.radiusProperty(), p.radius(), Interpolator.EASE_BOTH)));
            grow.playFromStart();
            orb.getStyleClass().removeAll("breath-in", "breath-hold", "breath-out");
            orb.getStyleClass().add(p.css());
        };
        Timeline clock = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            st[1]--;
            if (st[1] <= 0) {
                st[0] = (st[0] + 1) % phases.size();
                if (st[0] == 0) st[2]++;
                Phase p = phases.get(st[0]);
                st[1] = p.secs();
                phase.setText(p.name());
                guide.setText(p.tip());
                cycles.setText("cycle " + st[2]);
                animate.run();
            }
            count.setText(String.valueOf(st[1]));
        }));
        clock.setCycleCount(Timeline.INDEFINITE);
        animate.run();
        clock.play();
        host.show(sheet(560, host.header(box ? "Box breathing" : "4-7-8 calming breath",
                box ? "In 4 · hold 4 · out 4 · hold 4. Used by athletes and pilots to stay steady."
                    : "Inhale 4 s · hold 7 s · exhale 8 s. Four rounds is plenty."), body), () -> { clock.stop(); grow.stop(); });
    }

    // ---- 5-4-3-2-1 grounding

    public void grounding() {
        String[][] steps = {
                {"5", "things you can SEE", "Look around slowly. A colour, a shadow, the corner of the room…"},
                {"4", "things you can TOUCH", "Your sleeve, the chair under you, the cool desk…"},
                {"3", "things you can HEAR", "A fan, distant traffic, your own breathing…"},
                {"2", "things you can SMELL", "Tea, soap, fresh air. Or two smells you like."},
                {"1", "thing you can TASTE", "Or take a sip of water and notice it."}};
        Label big = label("5", "ground-num");
        Label what = label(steps[0][1], "ground-what");
        Label tip = label(steps[0][2], "breath-guide");
        HBox dots = new HBox(8);
        dots.setAlignment(Pos.CENTER);
        for (int k = 0; k < 5; k++) { Circle c = new Circle(4); c.getStyleClass().add("step-dot"); dots.getChildren().add(c); }
        Button next = Ui.button(null, "Next  →", "new-chat");
        VBox body = new VBox(10, big, what, tip, dots, next);
        body.setAlignment(Pos.CENTER);
        body.setPadding(new Insets(10, 0, 10, 0));
        int[] i = {0};
        Runnable paint = () -> {
            for (int k = 0; k < 5; k++) dots.getChildren().get(k).getStyleClass().remove("step-dot-on");
            if (i[0] < 5) dots.getChildren().get(i[0]).getStyleClass().add("step-dot-on");
        };
        paint.run();
        next.setOnAction(e -> {
            i[0]++;
            if (i[0] >= 5) {
                big.setText("✦");
                what.setText("You're here, right now.");
                tip.setText("Your mind came back to this moment. Well done. Take one slow breath before you go.");
                next.setText("Done");
                next.setOnAction(x -> host.close());
            } else {
                big.setText(steps[i[0]][0]);
                what.setText(steps[i[0]][1]);
                tip.setText(steps[i[0]][2]);
            }
            paint.run();
            Ui.rise(big, 10, 300, 0);
        });
        host.show(sheet(560, host.header("5-4-3-2-1 grounding", "Name them in your head or out loud. Take your time."), body), null);
    }

    // ---- body scan (2 minutes, 8 steps)

    public void bodyScan() {
        String[] steps = {
                "Sit or lie comfortably. Let your eyes close or rest softly on one spot.",
                "Notice your feet. Feel them heavy and supported. Let them soften.",
                "Move up to your legs. Let your knees and thighs relax.",
                "Your belly. Let it rise and fall with each easy breath.",
                "Your chest and heart. Nothing to fix; just notice.",
                "Your shoulders. Let them drop away from your ears.",
                "Your jaw, your forehead, around your eyes. Unclench, smooth out.",
                "Now your whole body at once, breathing gently. You did this for yourself."};
        Label text = label(steps[0], "scan-text");
        text.setMinHeight(90);
        text.setAlignment(Pos.CENTER);
        Rectangle track = new Rectangle(420, 4);
        track.getStyleClass().add("scan-track");
        Rectangle bar = new Rectangle(0, 4);
        bar.getStyleClass().add("scan-bar");
        StackPane prog = new StackPane(track, bar);
        StackPane.setAlignment(bar, Pos.CENTER_LEFT);
        prog.setMaxWidth(420);
        Label step = label("1 / 8", "hist-count");
        Button stop = Ui.button(null, "Finish", "mini");
        stop.setOnAction(e -> host.close());
        VBox body = new VBox(18, text, prog, step, stop);
        body.setAlignment(Pos.CENTER);
        int[] i = {0};
        boolean talk = Settings.voice;
        if (talk) Voice.speak(host.companion(), steps[0], -2);
        Timeline fill = new Timeline(new KeyFrame(Duration.ZERO, new KeyValue(bar.widthProperty(), 0)),
                new KeyFrame(Duration.seconds(120), new KeyValue(bar.widthProperty(), 420)));
        Timeline tl = new Timeline(new KeyFrame(Duration.seconds(15), e -> {
            i[0]++;
            if (i[0] >= steps.length) return;
            text.setText(steps[i[0]]);
            step.setText((i[0] + 1) + " / 8");
            Ui.rise(text, 8, 600, 0);
            if (talk) Voice.speak(host.companion(), steps[i[0]], -2);
        }));
        tl.setCycleCount(steps.length - 1);
        fill.play();
        tl.play();
        host.show(sheet(600, host.header("Body scan", "Two minutes. Follow the words" + (talk ? " and the voice." : ".")), body),
                () -> { tl.stop(); fill.stop(); Voice.stop(); });
    }

    // ---- write it, burn it

    public void burn() {
        TextArea area = new TextArea();
        area.setWrapText(true);
        area.setPrefRowCount(7);
        area.setPromptText("What's weighing on you? Write it all out. Nobody will read it, not even " + host.companion().name() + ".");
        area.getStyleClass().add("setup-area");
        Label paper = label("", "burn-paper");
        paper.setVisible(false);
        StackPane stack = new StackPane(area, paper);
        stack.setMinHeight(170);
        Pane embers = new Pane();
        embers.setMouseTransparent(true);
        stack.getChildren().add(embers);
        Label after = label("", "burn-after");
        Button burnBtn = Ui.button(null, "🔥  Burn it", "burn-btn");
        burnBtn.setOnAction(e -> {
            String text = area.getText().strip();
            if (text.isEmpty()) { area.requestFocus(); return; }
            area.clear();
            area.setVisible(false);
            paper.setText(text);
            paper.setVisible(true);
            burnBtn.setDisable(true);
            GaussianBlur blur = new GaussianBlur(0);
            paper.setEffect(blur);
            Timeline fire = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(paper.opacityProperty(), 1), new KeyValue(blur.radiusProperty(), 0),
                            new KeyValue(paper.translateYProperty(), 0)),
                    new KeyFrame(Duration.millis(700), new KeyValue(paper.textFillProperty(), Color.web("#fdba74"))),
                    new KeyFrame(Duration.millis(2600), new KeyValue(paper.opacityProperty(), 0, Interpolator.EASE_IN),
                            new KeyValue(blur.radiusProperty(), 22), new KeyValue(paper.translateYProperty(), -70, Interpolator.EASE_IN),
                            new KeyValue(paper.textFillProperty(), Color.web("#7c2d12"))));
            for (int k = 0; k < 26; k++) {
                Circle c = new Circle(1.5 + RNG.nextDouble() * 2.5, Color.web(RNG.nextBoolean() ? "#fb923c" : "#fde68a"));
                c.setOpacity(0);
                c.relocate(30 + RNG.nextDouble() * 520, 80 + RNG.nextDouble() * 80);
                embers.getChildren().add(c);
                TranslateTransition up = new TranslateTransition(Duration.millis(1400 + RNG.nextInt(1400)), c);
                up.setByY(-120 - RNG.nextInt(80));
                up.setByX(RNG.nextInt(40) - 20);
                FadeTransition f = new FadeTransition(Duration.millis(1600 + RNG.nextInt(1000)), c);
                f.setFromValue(0.95);
                f.setToValue(0);
                ParallelTransition pt = new ParallelTransition(up, f);
                pt.setDelay(Duration.millis(200 + RNG.nextInt(900)));
                pt.play();
            }
            fire.setOnFinished(x -> {
                paper.setVisible(false);
                paper.setEffect(null);
                paper.setTranslateY(0);
                paper.setOpacity(1);
                embers.getChildren().clear();
                after.setText("Gone. You don't have to carry that one right now.");
                Ui.rise(after, 8, 500, 0);
                area.setVisible(true);
                burnBtn.setDisable(false);
            });
            fire.play();
        });
        HBox foot = new HBox(12, burnBtn, after);
        foot.setAlignment(Pos.CENTER_LEFT);
        host.show(sheet(640, host.header("Write it, burn it", "Putting a feeling into words takes away some of its weight. "
                + "This is never saved."), stack, foot), null);
        area.requestFocus();
    }

    // ---- gratitude jar

    public void jar() {
        List<Map<String, Object>> goods = Journal.goods();
        // the jar: one glowing light per good moment
        StackPane jarBox = new StackPane();
        Rectangle glass = new Rectangle(150, 190);
        glass.setArcWidth(48);
        glass.setArcHeight(48);
        glass.getStyleClass().add("jar-glass");
        Rectangle lid = new Rectangle(96, 16);
        lid.setArcWidth(10);
        lid.setArcHeight(10);
        lid.getStyleClass().add("jar-lid");
        Pane lights = new Pane();
        lights.setMaxSize(150, 190);
        Random r = new Random(goods.size() * 31L);
        for (int k = 0; k < Math.min(goods.size(), 40); k++) {
            Circle c = new Circle(4 + r.nextDouble() * 3);
            c.getStyleClass().add("jar-light");
            c.relocate(18 + r.nextDouble() * 104, 190 - 26 - r.nextDouble() * Math.min(150, 30 + goods.size() * 9));
            lights.getChildren().add(c);
            ScaleTransition tw = new ScaleTransition(Duration.millis(1400 + r.nextInt(1600)), c);
            tw.setToX(1.35);
            tw.setToY(1.35);
            tw.setAutoReverse(true);
            tw.setCycleCount(Timeline.INDEFINITE);
            tw.play();
        }
        Label count = label(goods.size() == 1 ? "1 good moment" : goods.size() + " good moments", "jar-count");
        count.setMinWidth(Region.USE_PREF_SIZE);   // one line: it wrapped to "moment / s" in the 150px column
        jarBox.getChildren().addAll(glass, lights);
        VBox jarCol = new VBox(-2, lid, jarBox, count);
        VBox.setMargin(count, new Insets(8, 0, 0, 0));
        jarCol.setAlignment(Pos.TOP_CENTER);

        Label picked = label(goods.isEmpty() ? "Your jar is empty. Add the first small good thing, even “the tea was nice today”."
                : "Tap “Pull one out” on a low day.", "jar-note");
        picked.setMinHeight(64);
        Button pull = Ui.button(Ui.I_HEART, "Pull one out", "care-btn");
        pull.setDisable(goods.isEmpty());
        pull.setOnAction(e -> {
            Map<String, Object> g = Journal.randomGood();
            if (g == null) return;
            picked.setText("“" + g.get("text") + "”\n— you, " + Journal.when(String.valueOf(g.get("time")).split(" ")[0]));
            Ui.rise(picked, 10, 400, 0);
        });
        VBox right = new VBox(12, picked, pull);
        right.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(right, Priority.ALWAYS);
        HBox top = new HBox(28, jarCol, right);
        top.setAlignment(Pos.CENTER_LEFT);

        TextField input = new TextField();
        input.setPromptText("Something good from today, however small…");
        input.getStyleClass().add("setup-field");
        HBox.setHgrow(input, Priority.ALWAYS);
        Button add = Ui.button(Ui.I_ADD, "Add", "new-chat");
        Runnable doAdd = () -> {
            if (input.getText().isBlank()) return;
            Journal.addGood(input.getText());
            host.flash("Added to your jar ✦");
            jar();
        };
        add.setOnAction(e -> doAdd.run());
        input.setOnAction(e -> doAdd.run());
        HBox addRow = new HBox(10, input, add);
        addRow.setAlignment(Pos.CENTER_LEFT);

        VBox list = new VBox(6);
        for (int k = goods.size() - 1; k >= 0 && k >= goods.size() - 6; k--) {
            Map<String, Object> g = goods.get(k);
            Label t = label("✦  " + g.get("text"), "hist-text");
            HBox.setHgrow(t, Priority.ALWAYS);
            t.setMaxWidth(Double.MAX_VALUE);
            Button del = Ui.iconButton(Ui.I_DELETE, "Remove");
            del.setOnAction(e -> { Journal.removeGood(g); jar(); });
            HBox row = new HBox(8, t, del);
            row.setAlignment(Pos.CENTER_LEFT);
            list.getChildren().add(row);
        }
        VBox s = sheet(640, host.header("Gratitude jar", "Small good moments add up. They're here when you need them."),
                top, addRow, list);
        host.show(scroller(s), null);
        input.requestFocus();
    }

    // ================================================================ sleep mode

    /** Full-screen dim breathing orb; the companion speaks soft lines towards sleep. Returns a stopper. */
    public Runnable sleep(Region full, Runnable onClose) {
        Companion c = host.companion();
        List<String> lines = c.male() ? List.of(
                "Hey. The day is done now. You did enough today, bro.",
                "Let your shoulders drop. Unclench your jaw. Good.",
                "Breathe in slowly… and let it out even slower.",
                "Whatever is waiting for tomorrow can wait. Tonight, you rest.",
                "Feel the bed holding you. You don't have to hold anything up right now.",
                "Each breath, a little heavier. A little softer.",
                "Naan irukken. Close your eyes, da.",
                "Goodnight. Sleep well.")
                : List.of(
                "Hey you. The day is over now, and you made it through. That's enough.",
                "Let your body sink a little deeper into the bed.",
                "Breathe in gently… and breathe out, slow and soft.",
                "Tomorrow's worries can wait outside the door tonight, da.",
                "Soften your forehead. Let your hands go loose.",
                "You're safe. You're warm. There's nothing you need to do.",
                "Kavala padadha. Close your eyes now.",
                "Goodnight. Sleep softly.");
        Circle orb = new Circle(70);
        orb.getStyleClass().add("sleep-orb");
        Timeline breathe = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(orb.radiusProperty(), 70)),
                new KeyFrame(Duration.seconds(4), new KeyValue(orb.radiusProperty(), 120, Interpolator.EASE_BOTH)),
                new KeyFrame(Duration.seconds(10), new KeyValue(orb.radiusProperty(), 70, Interpolator.EASE_BOTH)));
        breathe.setCycleCount(Timeline.INDEFINITE);
        breathe.play();
        Label text = label(lines.get(0), "sleep-text");
        text.setMaxWidth(560);
        text.setAlignment(Pos.CENTER);
        text.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        Label hint = label("breathe in as it grows · out as it shrinks · click anywhere to leave", "sleep-hint");
        VBox col = new VBox(48, new StackPane(orb) {{ setMinSize(260, 260); setMaxSize(260, 260); }}, text, hint);
        col.setAlignment(Pos.CENTER);
        StackPane root = (StackPane) full;
        root.getChildren().setAll(col);
        root.getStyleClass().add("sleep-mode");

        boolean[] talk = {true};   // sleep mode always talks: that is the point of it
        Voice.speak(c, lines.get(0), -3);
        int[] i = {0};
        Timeline next = new Timeline(new KeyFrame(Duration.seconds(13), e -> {
            i[0]++;
            if (i[0] >= lines.size()) return;
            FadeTransition out = new FadeTransition(Duration.millis(900), text);
            out.setToValue(0);
            out.setOnFinished(x -> {
                text.setText(lines.get(i[0]));
                FadeTransition in = new FadeTransition(Duration.millis(1400), text);
                in.setToValue(1);
                in.play();
                if (talk[0]) Voice.speak(c, lines.get(i[0]), -3);
            });
            out.play();
        }));
        next.setCycleCount(lines.size() - 1);
        next.play();
        PauseTransition fadeHint = new PauseTransition(Duration.seconds(8));
        fadeHint.setOnFinished(e -> { FadeTransition f = new FadeTransition(Duration.seconds(2), hint); f.setToValue(0.15); f.play(); });
        fadeHint.play();
        root.setOnMouseClicked(e -> onClose.run());
        return () -> { breathe.stop(); next.stop(); fadeHint.stop(); Voice.stop(); };
    }
}
