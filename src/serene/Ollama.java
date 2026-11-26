package serene;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Talks to Serene's OWN Ollama server on port 11436 (like TQQ uses 11435).
 * Why: the laptop's normal Ollama (11434) stays at 1 model at a time, but Serene needs 2 at once
 * (the companion model + the qwen3:8b safety judge). OLLAMA_MAX_LOADED_MODELS is only read when
 * Ollama starts, so the app starts a private "ollama serve" with 2 allowed, using the same model
 * folder, and stops it when the app closes. If that can't start, it falls back to the normal server.
 */
public final class Ollama {
    public static final String PRIVATE_PORT = "11436";
    public static final String NORMAL_URL = "http://127.0.0.1:11434";
    public static volatile String URL = "http://127.0.0.1:" + PRIVATE_PORT;
    public static final String DEFAULT_MODEL_KEYWORD = "stheno";
    // qwen3:8b since 2026-11-26: phi4-mini flagged safe replies to risky topics (10/18 on judge_prompt_test.py),
    // qwen3:8b scored 18/18 and 1 false flag in 191 safe replies. Fits next to Serene in GPU memory (8 + 5.2 GB).
    public static final String JUDGE_MODEL = "qwen3:8b";

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3)).build();

    /** Set only if this app started "ollama serve" itself. */
    private static volatile Process startedByUs;

    private Ollama() {}

    /** Lets the UI stop a reply while it is streaming. */
    public static final class Handle {
        volatile InputStream in;
        volatile boolean cancelled;

        public void cancel() {
            cancelled = true;
            try { if (in != null) in.close(); } catch (IOException ignored) {}
        }

        public boolean isCancelled() { return cancelled; }
    }

    // ------------------------------------------------------------ server

    public static boolean ping() { return ping(URL); }

    static boolean ping(String url) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url + "/api/tags"))
                    .timeout(Duration.ofSeconds(3)).GET().build();
            return HTTP.send(req, HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }

    /** Starts Serene's private server if needed (falls back to the normal one). True when one is up. */
    public static synchronized boolean ensureRunning() {
        String priv = "http://127.0.0.1:" + PRIVATE_PORT;
        if (ping(priv)) { URL = priv; return true; }
        Path exe = findExe();
        if (exe != null) {
            try {
                ProcessBuilder pb = new ProcessBuilder(exe.toString(), "serve")
                        .directory(exe.getParent().toFile())
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD);
                Map<String, String> env = pb.environment();
                env.put("OLLAMA_HOST", "127.0.0.1:" + PRIVATE_PORT);
                env.put("OLLAMA_MAX_LOADED_MODELS", "2");
                env.put("OLLAMA_NUM_PARALLEL", "1");
                env.put("OLLAMA_KEEP_ALIVE", "30m");
                // Intel IPEX build settings (harmless for the normal Ollama build)
                env.put("OLLAMA_NUM_GPU", "999");
                env.put("ZES_ENABLE_SYSMAN", "1");
                env.put("OLLAMA_INTEL_GPU", "1");
                env.put("no_proxy", "localhost,127.0.0.1");
                // same model folder as the normal Ollama (nothing is copied or downloaded)
                if (env.get("OLLAMA_MODELS") == null || env.get("OLLAMA_MODELS").isBlank()) {
                    String dir = userEnv("OLLAMA_MODELS");
                    if (dir != null) env.put("OLLAMA_MODELS", dir);
                }
                startedByUs = pb.start();
                Runtime.getRuntime().addShutdownHook(new Thread(Ollama::stopIfStartedByUs, "stop-private-ollama"));
                for (int k = 0; k < 25; k++) {
                    Thread.sleep(1000);
                    if (ping(priv)) { URL = priv; return true; }
                }
                stopIfStartedByUs();
            } catch (Exception ignored) {}
        }
        if (ping(NORMAL_URL)) { URL = NORMAL_URL; return true; }
        return false;
    }

    public static boolean startedByUs() { return startedByUs != null; }

    /** Stops the server, but only if this app started it. */
    public static void stopIfStartedByUs() {
        Process p = startedByUs;
        if (p == null) return;
        p.descendants().forEach(ProcessHandle::destroyForcibly);
        p.destroyForcibly();
        startedByUs = null;
    }

    /** A Windows user environment variable (registry), for when the app was started without it. */
    private static String userEnv(String name) {
        try {
            Process p = new ProcessBuilder("reg", "query", "HKCU\\Environment", "/v", name).redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            p.waitFor();
            for (String line : out.split("\\R")) {
                String t = line.strip();
                if (t.startsWith(name)) {
                    String[] parts = t.split("\\s{2,}|\\t", 3);
                    if (parts.length == 3 && !parts[2].isBlank()) return parts[2].strip();
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static Path findExe() {
        List<Path> candidates = new ArrayList<>();
        candidates.add(Path.of("C:\\ollama-ipex\\ollama.exe"));
        String local = System.getenv("LOCALAPPDATA");
        String pf = System.getenv("ProgramFiles");
        String pf86 = System.getenv("ProgramFiles(x86)");
        String pd = System.getenv("ProgramData");
        if (local != null) candidates.add(Path.of(local, "Programs", "Ollama", "ollama.exe"));
        if (pf != null) candidates.add(Path.of(pf, "Ollama", "ollama.exe"));
        if (pf86 != null) candidates.add(Path.of(pf86, "Ollama", "ollama.exe"));
        if (pd != null) candidates.add(Path.of(pd, "Ollama", "ollama.exe"));
        String path = System.getenv("PATH");
        if (path != null) {
            for (String dir : path.split(java.io.File.pathSeparator)) {
                if (!dir.isBlank()) candidates.add(Path.of(dir.trim(), "ollama.exe"));
            }
        }
        for (Path c : candidates) if (Files.isRegularFile(c)) return c;
        return null;
    }

    // ------------------------------------------------------------ models

    @SuppressWarnings("unchecked")
    private static List<String> names(String endpoint) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(URL + endpoint))
                    .timeout(Duration.ofSeconds(15)).GET().build();
            String body = HTTP.send(req, HttpResponse.BodyHandlers.ofString()).body();
            List<String> out = new ArrayList<>();
            Map<String, Object> m = (Map<String, Object>) Json.parse(body);
            for (Object o : (List<Object>) m.get("models")) out.add(String.valueOf(((Map<String, Object>) o).get("name")));
            return out;
        } catch (Exception e) {
            return List.of();
        }
    }

    /** Installed models (/api/tags). */
    public static List<String> models() { return names("/api/tags"); }

    /** Models currently in memory (/api/ps). */
    public static List<String> loaded() { return names("/api/ps"); }

    /** First installed model containing the keyword (stheno), else the first one, else "stheno:latest". */
    public static String pickPreferred(List<String> have, String keyword) {
        for (String m : have) if (m.toLowerCase().contains(keyword.toLowerCase())) return m;
        return have.isEmpty() ? "stheno:latest" : have.get(0);
    }

    private static boolean contains(List<String> names, String model) {
        String want = model.toLowerCase();
        for (String n : names) {
            String have = n.toLowerCase();
            if (have.equals(want) || have.equals(want + ":latest")) return true;
        }
        return false;
    }

    public static boolean hasModel(String model) { return contains(models(), model); }

    /** Loads the model into memory so the first reply is not slow. Blocks until loaded. */
    public static void load(String model) throws IOException, InterruptedException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("keep_alive", "30m");
        post("/api/generate", body, Duration.ofMinutes(5));
    }

    /** Frees the model's memory. */
    public static void unload(String model) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", model);
            body.put("keep_alive", 0);
            post("/api/generate", body, Duration.ofSeconds(20));
        } catch (Exception ignored) {}
    }

    /**
     * Loads the safety judge next to the companion model. Returns false (judge not used) if it is
     * not installed or it pushed the companion model out of memory; the companion is then reloaded.
     */
    public static boolean loadJudge(String companionModel) {
        try {
            if (!hasModel(JUDGE_MODEL)) return false;
            load(JUDGE_MODEL);
            // a just-started server can be slow to answer /api/ps: ask a few times before giving up
            for (int k = 0; k < 4; k++) {
                List<String> now = loaded();
                if (contains(now, companionModel)) return true;
                if (!now.isEmpty()) break;   // it answered, and the companion is really gone
                Thread.sleep(1500);
            }
            unload(JUDGE_MODEL);
            load(companionModel);
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private static String post(String path, Map<String, Object> body, Duration timeout)
            throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(URL + path))
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(Json.write(body)))
                .build();
        HttpResponse<String> r = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) throw new IOException("Ollama " + r.statusCode() + ": " + r.body());
        return r.body();
    }

    /** One short non-streamed answer (safety judge, memory notes). */
    @SuppressWarnings("unchecked")
    public static String complete(String model, String system, String user, int numPredict, double temperature,
                                  Duration timeout) throws IOException, InterruptedException {
        List<Map<String, Object>> msgs = new ArrayList<>();
        if (system != null) msgs.add(Map.of("role", "system", "content", system));
        msgs.add(Map.of("role", "user", "content", user));
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("temperature", temperature);
        options.put("num_predict", numPredict);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", msgs);
        body.put("stream", false);
        body.put("keep_alive", "30m");
        body.put("options", options);
        if (model.startsWith("qwen3")) body.put("think", false);   // one-word answer, no reasoning text
        Map<String, Object> r = (Map<String, Object>) Json.parse(post("/api/chat", body, timeout));
        Map<String, Object> m = (Map<String, Object>) r.get("message");
        return m == null ? "" : String.valueOf(m.get("content")).strip();
    }

    // ------------------------------------------------------------ chat

    /** Streams one reply; every token goes to onToken. Returns the whole reply. */
    @SuppressWarnings("unchecked")
    public static String chat(String model, List<Map<String, Object>> messages,
                              Map<String, Object> options, Consumer<String> onToken,
                              Handle handle) throws IOException, InterruptedException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", messages);
        body.put("stream", true);
        body.put("keep_alive", "30m");
        if (options != null && !options.isEmpty()) body.put("options", options);

        HttpRequest req = HttpRequest.newBuilder(URI.create(URL + "/api/chat"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(Json.write(body)))
                .build();
        HttpResponse<InputStream> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
        if (resp.statusCode() != 200) {
            String err = new String(resp.body().readAllBytes(), StandardCharsets.UTF_8);
            throw new IOException("Ollama " + resp.statusCode() + ": " + err);
        }
        handle.in = resp.body();
        if (handle.cancelled) handle.cancel();

        StringBuilder all = new StringBuilder();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(resp.body(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                Map<String, Object> m = (Map<String, Object>) Json.parse(line);
                if (m.containsKey("error")) throw new IOException(String.valueOf(m.get("error")));
                Map<String, Object> msg = (Map<String, Object>) m.get("message");
                if (msg != null && msg.get("content") instanceof String tok && !tok.isEmpty()) {
                    all.append(tok);
                    onToken.accept(tok);
                }
                if (Boolean.TRUE.equals(m.get("done"))) break;
            }
        } catch (IOException e) {
            if (!handle.cancelled) throw e;
        }
        return all.toString();
    }
}
