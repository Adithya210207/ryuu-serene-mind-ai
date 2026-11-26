package serene;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.TargetDataLine;
import java.io.File;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/**
 * Voice, fully offline.
 * Speaking: Windows' built-in voices (Alpha = Microsoft David, Steffy = Microsoft Zira) through System.Speech.
 * Listening: records the microphone to a 16 kHz WAV, then
 *   - whisper.cpp if tools/whisper/ has whisper-cli.exe and a ggml-*.bin model (understands Tamil + English), else
 *   - the Windows English speech recognizer (no download needed, English only).
 */
public final class Voice {
    private Voice() {}

    private static volatile Process speaking;

    // ------------------------------------------------------------ speaking

    /** Speaks the text (stops anything already being spoken). rate: -10 (slow) .. 10 (fast). */
    public static void speak(Companion c, String text, int rate) {
        stop();
        if (text == null || text.isBlank()) return;
        String voice = c.male() ? "Microsoft David Desktop" : "Microsoft Zira Desktop";
        String script = "Add-Type -AssemblyName System.Speech;"
                + "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer;"
                + "try { $s.SelectVoice('" + voice + "') } catch {};"
                + "$s.Rate = " + rate + ";"
                + "$t = [Console]::In.ReadToEnd();"
                + "$s.Speak($t)";
        try {
            Process p = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-EncodedCommand", encode(script))
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            try (OutputStream os = p.getOutputStream()) {
                os.write(clean(text).getBytes(StandardCharsets.UTF_8));
            }
            speaking = p;
        } catch (Exception ignored) {}
    }

    public static void stop() {
        Process p = speaking;
        speaking = null;
        if (p != null) { p.descendants().forEach(ProcessHandle::destroyForcibly); p.destroyForcibly(); }
    }

    public static boolean isSpeaking() { Process p = speaking; return p != null && p.isAlive(); }

    /** Drops emoji and symbols the voices read out oddly. */
    static String clean(String t) {
        return t.replaceAll("[\\p{So}\\p{Cn}*_~#]", " ").replace("…", ". ").replaceAll("\\s{2,}", " ").strip();
    }

    private static String encode(String script) {
        return Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
    }

    // ------------------------------------------------------------ listening

    /** One microphone recording in progress. */
    public static final class Recording {
        private final TargetDataLine line;
        private final File file;
        private final Thread writer;

        private Recording(TargetDataLine line, File file) {
            this.line = line;
            this.file = file;
            this.writer = new Thread(() -> {
                try { AudioSystem.write(new AudioInputStream(line), AudioFileFormat.Type.WAVE, file); }
                catch (Exception ignored) {}
            }, "mic");
            writer.setDaemon(true);
            writer.start();
        }

        /** Stops recording and returns the WAV file. */
        public File stop() throws InterruptedException {
            line.stop();
            line.close();
            writer.join(3000);
            return file;
        }
    }

    public static Recording record() throws Exception {
        AudioFormat fmt = new AudioFormat(16000f, 16, 1, true, false);
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, fmt);
        if (!AudioSystem.isLineSupported(info)) throw new IllegalStateException("No microphone found");
        TargetDataLine line = (TargetDataLine) AudioSystem.getLine(info);
        line.open(fmt);
        line.start();
        File f = File.createTempFile("serene-voice", ".wav");
        f.deleteOnExit();
        return new Recording(line, f);
    }

    /** Folder for the optional whisper.cpp files. */
    public static Path whisperDir() { return Main.HOME.resolve("tools").resolve("whisper"); }

    static Path whisperExe() {
        for (String n : new String[] {"whisper-cli.exe", "main.exe"}) {
            Path p = whisperDir().resolve(n);
            if (Files.isRegularFile(p)) return p;
        }
        return null;
    }

    static Path whisperModel() {
        try (var s = Files.list(whisperDir())) {
            return s.filter(p -> p.getFileName().toString().matches("ggml-.*\\.bin")).findFirst().orElse(null);
        } catch (Exception e) { return null; }
    }

    public static boolean hasWhisper() { return whisperExe() != null && whisperModel() != null; }

    /** Speech in the WAV file -> text ("" if nothing was understood). */
    public static String transcribe(File wav) throws Exception {
        String text = hasWhisper() ? whisper(wav) : windows(wav);
        return text.replaceAll("\\[[^\\]]*\\]", " ").replaceAll("\\([^)]*\\)", " ").replaceAll("\\s{2,}", " ").strip();
    }

    private static String whisper(File wav) throws Exception {
        Process p = new ProcessBuilder(whisperExe().toString(), "-m", whisperModel().toString(), "-f", wav.getAbsolutePath(),
                "-l", "auto", "-nt", "-np", "-t", "4")
                .directory(whisperDir().toFile()).redirectErrorStream(false).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        p.waitFor(2, TimeUnit.MINUTES);
        return out.replaceAll("\\R", " ");
    }

    private static String windows(File wav) throws Exception {
        String script = "Add-Type -AssemblyName System.Speech;"
                + "$r = New-Object System.Speech.Recognition.SpeechRecognitionEngine([System.Globalization.CultureInfo]'en-US');"
                + "$r.LoadGrammar((New-Object System.Speech.Recognition.DictationGrammar));"
                + "$r.SetInputToWaveFile('" + wav.getAbsolutePath().replace("'", "''") + "');"
                + "$out = @(); while ($true) { $x = $r.Recognize(); if ($x -eq $null) { break }; $out += $x.Text };"
                + "[Console]::OutputEncoding = [Text.Encoding]::UTF8; $out -join ' '";
        Process p = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-EncodedCommand", encode(script))
                .redirectErrorStream(false).start();
        p.getOutputStream().close();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        p.waitFor(2, TimeUnit.MINUTES);
        return out.strip();
    }
}
