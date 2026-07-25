import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Clarinha's Personal - Backend em Java puro (sem dependencias externas).
 *
 * Como rodar:
 *   javac ClarinhaServer.java
 *   java ClarinhaServer
 *
 * A API sobe em http://localhost:5000
 * Os dados ficam salvos no arquivo clarinha_data.json, na mesma pasta.
 *
 * Endpoints:
 *   GET    /api/health
 *   GET    /api/routines
 *   POST   /api/routines            body: {"name":"...", "exercises":[{"name":"..."}]}
 *   PUT    /api/routines/{id}       body: {"name":"...", "exercises":[...]}
 *   DELETE /api/routines/{id}
 *
 *   GET    /api/history
 *   POST   /api/history             body: {"name":"...", "date":"...", "exercises":[...], "durationSeconds":123, "volume":456}
 *   DELETE /api/history/{id}
 *
 *   GET    /api/active
 *   PUT    /api/active              body: objeto do treino ativo, ou null/vazio pra limpar
 *
 *   GET    /api/bodyweight
 *   POST   /api/bodyweight          body: {"weight":62.5, "date":"..."}
 *   DELETE /api/bodyweight/{id}
 *
 *   GET    /api/measurements
 *   POST   /api/measurements        body: {"date":"...", "values":{"arm":35,"waist":80,...}}
 *   DELETE /api/measurements/{id}
 *
 *   GET    /api/exercise-photos                 -> mapa { "Nome do exercicio": "data:image/jpeg;base64,..." }
 *   PUT    /api/exercise-photos     body: {"name":"...", "photo":"data:image/jpeg;base64,..."}
 *   DELETE /api/exercise-photos     body: {"name":"..."}
 *
 *   GET    /api/settings                         -> mapa { "weeklyGoal": 4 }
 *   PUT    /api/settings            body: {"weeklyGoal": 4}  (mescla com o que ja existe)
 */
public class ClarinhaServer {

    static final String DATA_FILE = "clarinha_data.json";
    static final int PORT = 5000;
    static final ReentrantLock LOCK = new ReentrantLock();

    static Map<String, Object> db;

    public static void main(String[] args) throws IOException {
        loadDb();

        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
        server.createContext("/api/health", ClarinhaServer::handleHealth);
        server.createContext("/api/routines", ClarinhaServer::handleRoutines);
        server.createContext("/api/history", ClarinhaServer::handleHistory);
        server.createContext("/api/active", ClarinhaServer::handleActive);
        server.createContext("/api/bodyweight", ClarinhaServer::handleBodyweight);
        server.createContext("/api/measurements", ClarinhaServer::handleMeasurements);
        server.createContext("/api/exercise-photos", ClarinhaServer::handleExercisePhotos);
        server.createContext("/api/settings", ClarinhaServer::handleSettings);
        server.createContext("/", ClarinhaServer::handleStatic);
        server.setExecutor(null);
        server.start();

        System.out.println("Clarinha's Personal backend rodando em http://localhost:" + PORT);
        System.out.println("Abre esse link no navegador: http://localhost:" + PORT + "/");
        System.out.println("Dados salvos em: " + new File(DATA_FILE).getAbsolutePath());
        System.out.println("Deixa essa janela aberta enquanto usa o app. Pra parar, feche a janela ou Ctrl+C.");
    }

    // ---------------- persistencia ----------------

    @SuppressWarnings("unchecked")
    static void loadDb() {
        LOCK.lock();
        try {
            File f = new File(DATA_FILE);
            if (f.exists()) {
                String content = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                Object parsed = Json.parse(content);
                if (parsed instanceof Map) {
                    db = (Map<String, Object>) parsed;
                } else {
                    db = new LinkedHashMap<>();
                }
            } else {
                db = new LinkedHashMap<>();
            }
            if (!(db.get("routines") instanceof List)) db.put("routines", new ArrayList<Object>());
            if (!(db.get("history") instanceof List)) db.put("history", new ArrayList<Object>());
            if (!(db.get("bodyweight") instanceof List)) db.put("bodyweight", new ArrayList<Object>());
            if (!(db.get("measurements") instanceof List)) db.put("measurements", new ArrayList<Object>());
            if (!(db.get("exercisePhotos") instanceof Map)) db.put("exercisePhotos", new LinkedHashMap<Object, Object>());
            if (!(db.get("settings") instanceof Map)) {
                Map<String, Object> defaultSettings = new LinkedHashMap<>();
                defaultSettings.put("weeklyGoal", 4);
                db.put("settings", defaultSettings);
            }
            if (!db.containsKey("active")) db.put("active", null);
        } catch (Exception e) {
            db = new LinkedHashMap<>();
            db.put("routines", new ArrayList<Object>());
            db.put("history", new ArrayList<Object>());
            db.put("bodyweight", new ArrayList<Object>());
            db.put("measurements", new ArrayList<Object>());
            db.put("exercisePhotos", new LinkedHashMap<Object, Object>());
            Map<String, Object> defaultSettings = new LinkedHashMap<>();
            defaultSettings.put("weeklyGoal", 4);
            db.put("settings", defaultSettings);
            db.put("active", null);
        } finally {
            LOCK.unlock();
        }
    }

    static void saveDb() {
        try {
            Files.write(Paths.get(DATA_FILE), Json.write(db).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            System.err.println("Erro ao salvar dados: " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    static List<Object> routines() {
        return (List<Object>) db.get("routines");
    }

    @SuppressWarnings("unchecked")
    static List<Object> history() {
        return (List<Object>) db.get("history");
    }

    @SuppressWarnings("unchecked")
    static List<Object> bodyweight() {
        return (List<Object>) db.get("bodyweight");
    }

    @SuppressWarnings("unchecked")
    static List<Object> measurements() {
        return (List<Object>) db.get("measurements");
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> exercisePhotos() {
        return (Map<String, Object>) db.get("exercisePhotos");
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> settings() {
        return (Map<String, Object>) db.get("settings");
    }

    // ---------------- helpers http ----------------

    static String readBody(HttpExchange ex) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        InputStream is = ex.getRequestBody();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) != -1) {
            baos.write(buf, 0, n);
        }
        return baos.toString("UTF-8");
    }

    static void sendJson(HttpExchange ex, int status, Object body) throws IOException {
        String json = (body == null) ? "null" : Json.write(body);
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        Headers headers = ex.getResponseHeaders();
        headers.add("Content-Type", "application/json; charset=utf-8");
        addCors(headers);
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    static void addCors(Headers headers) {
        headers.add("Access-Control-Allow-Origin", "*");
        headers.add("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        headers.add("Access-Control-Allow-Headers", "Content-Type");
    }

    static boolean handlePreflight(HttpExchange ex) throws IOException {
        if (ex.getRequestMethod().equalsIgnoreCase("OPTIONS")) {
            addCors(ex.getResponseHeaders());
            ex.sendResponseHeaders(204, -1);
            return true;
        }
        return false;
    }

    static String pathId(HttpExchange ex, String prefix) {
        String path = ex.getRequestURI().getPath();
        if (path.length() <= prefix.length()) return null;
        String rest = path.substring(prefix.length());
        if (rest.startsWith("/")) rest = rest.substring(1);
        return rest.isEmpty() ? null : rest;
    }

    static String uid() {
        return UUID.randomUUID().toString();
    }

    static String nowIso() {
        return Instant.now().toString();
    }

    static void errorResponse(HttpExchange ex, int status, String message) throws IOException {
        Map<String, Object> err = new LinkedHashMap<>();
        err.put("error", message);
        sendJson(ex, status, err);
    }

    // ---------------- handlers ----------------

    static void handleHealth(HttpExchange ex) throws IOException {
        if (handlePreflight(ex)) return;
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("status", "ok");
        sendJson(ex, 200, r);
    }

    @SuppressWarnings("unchecked")
    static void handleRoutines(HttpExchange ex) throws IOException {
        if (handlePreflight(ex)) return;
        String method = ex.getRequestMethod();
        String id = pathId(ex, "/api/routines");

        LOCK.lock();
        try {
            if (id == null) {
                if (method.equalsIgnoreCase("GET")) {
                    sendJson(ex, 200, routines());
                    return;
                }
                if (method.equalsIgnoreCase("POST")) {
                    Object parsedBody = Json.parse(readBody(ex));
                    if (!(parsedBody instanceof Map)) {
                        errorResponse(ex, 400, "corpo invalido");
                        return;
                    }
                    Map<String, Object> body = (Map<String, Object>) parsedBody;
                    String name = body.get("name") == null ? "" : body.get("name").toString().trim();
                    Object exercisesObj = body.get("exercises");
                    if (name.isEmpty() || !(exercisesObj instanceof List) || ((List<?>) exercisesObj).isEmpty()) {
                        errorResponse(ex, 400, "name e exercises (lista nao vazia) sao obrigatorios");
                        return;
                    }
                    Map<String, Object> routine = new LinkedHashMap<>();
                    routine.put("id", uid());
                    routine.put("name", name);
                    routine.put("exercises", exercisesObj);
                    routines().add(routine);
                    saveDb();
                    sendJson(ex, 201, routine);
                    return;
                }
                errorResponse(ex, 405, "metodo nao permitido");
                return;
            }

            Map<String, Object> found = null;
            for (Object o : routines()) {
                Map<String, Object> r = (Map<String, Object>) o;
                if (id.equals(r.get("id"))) {
                    found = r;
                    break;
                }
            }

            if (method.equalsIgnoreCase("PUT")) {
                if (found == null) {
                    errorResponse(ex, 404, "rotina nao encontrada");
                    return;
                }
                Object parsedBody = Json.parse(readBody(ex));
                if (!(parsedBody instanceof Map)) {
                    errorResponse(ex, 400, "corpo invalido");
                    return;
                }
                Map<String, Object> body = (Map<String, Object>) parsedBody;
                String name = body.get("name") == null ? "" : body.get("name").toString().trim();
                Object exercisesObj = body.get("exercises");
                if (name.isEmpty() || !(exercisesObj instanceof List) || ((List<?>) exercisesObj).isEmpty()) {
                    errorResponse(ex, 400, "name e exercises (lista nao vazia) sao obrigatorios");
                    return;
                }
                found.put("name", name);
                found.put("exercises", exercisesObj);
                saveDb();
                sendJson(ex, 200, found);
                return;
            }

            if (method.equalsIgnoreCase("DELETE")) {
                if (found == null) {
                    errorResponse(ex, 404, "rotina nao encontrada");
                    return;
                }
                routines().remove(found);
                saveDb();
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("deleted", true);
                sendJson(ex, 200, r);
                return;
            }

            errorResponse(ex, 405, "metodo nao permitido");
        } finally {
            LOCK.unlock();
        }
    }

    @SuppressWarnings("unchecked")
    static void handleHistory(HttpExchange ex) throws IOException {
        if (handlePreflight(ex)) return;
        String method = ex.getRequestMethod();
        String id = pathId(ex, "/api/history");

        LOCK.lock();
        try {
            if (id == null) {
                if (method.equalsIgnoreCase("GET")) {
                    List<Object> list = new ArrayList<>(history());
                    list.sort((a, b) -> {
                        String da = String.valueOf(((Map<String, Object>) a).get("date"));
                        String dbb = String.valueOf(((Map<String, Object>) b).get("date"));
                        return dbb.compareTo(da); // mais recente primeiro
                    });
                    sendJson(ex, 200, list);
                    return;
                }
                if (method.equalsIgnoreCase("POST")) {
                    Object parsedBody = Json.parse(readBody(ex));
                    if (!(parsedBody instanceof Map)) {
                        errorResponse(ex, 400, "corpo invalido");
                        return;
                    }
                    Map<String, Object> body = (Map<String, Object>) parsedBody;
                    Object exercisesObj = body.get("exercises");
                    if (!(exercisesObj instanceof List) || ((List<?>) exercisesObj).isEmpty()) {
                        errorResponse(ex, 400, "exercises (lista nao vazia) e obrigatorio");
                        return;
                    }
                    String name = body.get("name") == null ? "Treino" : body.get("name").toString().trim();
                    String date = body.get("date") == null ? nowIso() : body.get("date").toString();
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("id", uid());
                    entry.put("name", name);
                    entry.put("date", date);
                    entry.put("exercises", exercisesObj);
                    if (body.get("durationSeconds") != null) entry.put("durationSeconds", body.get("durationSeconds"));
                    if (body.get("volume") != null) entry.put("volume", body.get("volume"));
                    history().add(entry);
                    saveDb();
                    sendJson(ex, 201, entry);
                    return;
                }
                errorResponse(ex, 405, "metodo nao permitido");
                return;
            }

            if (method.equalsIgnoreCase("DELETE")) {
                Map<String, Object> found = null;
                for (Object o : history()) {
                    Map<String, Object> h = (Map<String, Object>) o;
                    if (id.equals(h.get("id"))) {
                        found = h;
                        break;
                    }
                }
                if (found == null) {
                    errorResponse(ex, 404, "treino nao encontrado");
                    return;
                }
                history().remove(found);
                saveDb();
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("deleted", true);
                sendJson(ex, 200, r);
                return;
            }

            errorResponse(ex, 405, "metodo nao permitido");
        } finally {
            LOCK.unlock();
        }
    }

    static void handleActive(HttpExchange ex) throws IOException {
        if (handlePreflight(ex)) return;
        String method = ex.getRequestMethod();

        LOCK.lock();
        try {
            if (method.equalsIgnoreCase("GET")) {
                sendJson(ex, 200, db.get("active"));
                return;
            }
            if (method.equalsIgnoreCase("PUT")) {
                String bodyStr = readBody(ex);
                Object parsed = (bodyStr == null || bodyStr.trim().isEmpty()) ? null : Json.parse(bodyStr);
                db.put("active", parsed);
                saveDb();
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("saved", true);
                sendJson(ex, 200, r);
                return;
            }
            errorResponse(ex, 405, "metodo nao permitido");
        } finally {
            LOCK.unlock();
        }
    }

    @SuppressWarnings("unchecked")
    static void handleBodyweight(HttpExchange ex) throws IOException {
        if (handlePreflight(ex)) return;
        String method = ex.getRequestMethod();
        String id = pathId(ex, "/api/bodyweight");

        LOCK.lock();
        try {
            if (id == null) {
                if (method.equalsIgnoreCase("GET")) {
                    sendJson(ex, 200, bodyweight());
                    return;
                }
                if (method.equalsIgnoreCase("POST")) {
                    Object parsedBody = Json.parse(readBody(ex));
                    if (!(parsedBody instanceof Map)) {
                        errorResponse(ex, 400, "corpo invalido");
                        return;
                    }
                    Map<String, Object> body = (Map<String, Object>) parsedBody;
                    Object weightObj = body.get("weight");
                    if (weightObj == null) {
                        errorResponse(ex, 400, "weight e obrigatorio");
                        return;
                    }
                    String date = body.get("date") == null ? nowIso() : body.get("date").toString();
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("id", uid());
                    entry.put("weight", weightObj);
                    entry.put("date", date);
                    bodyweight().add(entry);
                    saveDb();
                    sendJson(ex, 201, entry);
                    return;
                }
                errorResponse(ex, 405, "metodo nao permitido");
                return;
            }

            if (method.equalsIgnoreCase("DELETE")) {
                Map<String, Object> found = null;
                for (Object o : bodyweight()) {
                    Map<String, Object> b = (Map<String, Object>) o;
                    if (id.equals(b.get("id"))) {
                        found = b;
                        break;
                    }
                }
                if (found == null) {
                    errorResponse(ex, 404, "registro nao encontrado");
                    return;
                }
                bodyweight().remove(found);
                saveDb();
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("deleted", true);
                sendJson(ex, 200, r);
                return;
            }

            errorResponse(ex, 405, "metodo nao permitido");
        } finally {
            LOCK.unlock();
        }
    }

    @SuppressWarnings("unchecked")
    static void handleMeasurements(HttpExchange ex) throws IOException {
        if (handlePreflight(ex)) return;
        String method = ex.getRequestMethod();
        String id = pathId(ex, "/api/measurements");

        LOCK.lock();
        try {
            if (id == null) {
                if (method.equalsIgnoreCase("GET")) {
                    sendJson(ex, 200, measurements());
                    return;
                }
                if (method.equalsIgnoreCase("POST")) {
                    Object parsedBody = Json.parse(readBody(ex));
                    if (!(parsedBody instanceof Map)) {
                        errorResponse(ex, 400, "corpo invalido");
                        return;
                    }
                    Map<String, Object> body = (Map<String, Object>) parsedBody;
                    Object valuesObj = body.get("values");
                    if (!(valuesObj instanceof Map) || ((Map<?, ?>) valuesObj).isEmpty()) {
                        errorResponse(ex, 400, "values (objeto nao vazio) e obrigatorio");
                        return;
                    }
                    String date = body.get("date") == null ? nowIso() : body.get("date").toString();
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("id", uid());
                    entry.put("date", date);
                    entry.put("values", valuesObj);
                    measurements().add(entry);
                    saveDb();
                    sendJson(ex, 201, entry);
                    return;
                }
                errorResponse(ex, 405, "metodo nao permitido");
                return;
            }

            if (method.equalsIgnoreCase("DELETE")) {
                Map<String, Object> found = null;
                for (Object o : measurements()) {
                    Map<String, Object> m = (Map<String, Object>) o;
                    if (id.equals(m.get("id"))) {
                        found = m;
                        break;
                    }
                }
                if (found == null) {
                    errorResponse(ex, 404, "registro nao encontrado");
                    return;
                }
                measurements().remove(found);
                saveDb();
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("deleted", true);
                sendJson(ex, 200, r);
                return;
            }

            errorResponse(ex, 405, "metodo nao permitido");
        } finally {
            LOCK.unlock();
        }
    }

    @SuppressWarnings("unchecked")
    static void handleExercisePhotos(HttpExchange ex) throws IOException {
        if (handlePreflight(ex)) return;
        String method = ex.getRequestMethod();

        LOCK.lock();
        try {
            if (method.equalsIgnoreCase("GET")) {
                sendJson(ex, 200, exercisePhotos());
                return;
            }

            if (method.equalsIgnoreCase("PUT") || method.equalsIgnoreCase("POST")) {
                Object parsedBody = Json.parse(readBody(ex));
                if (!(parsedBody instanceof Map)) {
                    errorResponse(ex, 400, "corpo invalido");
                    return;
                }
                Map<String, Object> body = (Map<String, Object>) parsedBody;
                Object nameObj = body.get("name");
                Object photoObj = body.get("photo");
                if (nameObj == null || photoObj == null || nameObj.toString().trim().isEmpty()) {
                    errorResponse(ex, 400, "name e photo sao obrigatorios");
                    return;
                }
                exercisePhotos().put(nameObj.toString(), photoObj);
                saveDb();
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("name", nameObj);
                r.put("photo", photoObj);
                sendJson(ex, 200, r);
                return;
            }

            if (method.equalsIgnoreCase("DELETE")) {
                Object parsedBody = Json.parse(readBody(ex));
                if (!(parsedBody instanceof Map)) {
                    errorResponse(ex, 400, "corpo invalido");
                    return;
                }
                Map<String, Object> body = (Map<String, Object>) parsedBody;
                Object nameObj = body.get("name");
                if (nameObj == null) {
                    errorResponse(ex, 400, "name e obrigatorio");
                    return;
                }
                exercisePhotos().remove(nameObj.toString());
                saveDb();
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("deleted", true);
                sendJson(ex, 200, r);
                return;
            }

            errorResponse(ex, 405, "metodo nao permitido");
        } finally {
            LOCK.unlock();
        }
    }

    @SuppressWarnings("unchecked")
    static void handleSettings(HttpExchange ex) throws IOException {
        if (handlePreflight(ex)) return;
        String method = ex.getRequestMethod();

        LOCK.lock();
        try {
            if (method.equalsIgnoreCase("GET")) {
                sendJson(ex, 200, settings());
                return;
            }

            if (method.equalsIgnoreCase("PUT") || method.equalsIgnoreCase("POST")) {
                Object parsedBody = Json.parse(readBody(ex));
                if (!(parsedBody instanceof Map)) {
                    errorResponse(ex, 400, "corpo invalido");
                    return;
                }
                Map<String, Object> body = (Map<String, Object>) parsedBody;
                settings().putAll(body);
                saveDb();
                sendJson(ex, 200, settings());
                return;
            }

            errorResponse(ex, 405, "metodo nao permitido");
        } finally {
            LOCK.unlock();
        }
    }

    static void handleStatic(HttpExchange ex) throws IOException {
        if (handlePreflight(ex)) return;
        if (!ex.getRequestMethod().equalsIgnoreCase("GET")) {
            errorResponse(ex, 405, "metodo nao permitido");
            return;
        }
        String path = ex.getRequestURI().getPath();
        if (!path.equals("/")) {
            errorResponse(ex, 404, "nao encontrado");
            return;
        }
        File file = new File("clarinhas-personal.html");
        if (!file.exists()) {
            errorResponse(ex, 404, "coloque o arquivo clarinhas-personal.html na mesma pasta do ClarinhaServer.java");
            return;
        }
        byte[] bytes = Files.readAllBytes(file.toPath());
        Headers headers = ex.getResponseHeaders();
        headers.add("Content-Type", "text/html; charset=utf-8");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
}

/**
 * Mini biblioteca JSON, sem dependencias externas.
 * Suporta os tipos: Map (objeto), List (array), String, Long/Double (numero),
 * Boolean, e null. E o suficiente para o formato de dados deste app.
 */
class Json {

    static Object parse(String s) {
        Parser p = new Parser(s);
        p.skipWhitespace();
        return p.parseValue();
    }

    static String write(Object o) {
        StringBuilder sb = new StringBuilder();
        writeValue(o, sb);
        return sb.toString();
    }

    @SuppressWarnings("unchecked")
    private static void writeValue(Object o, StringBuilder sb) {
        if (o == null) {
            sb.append("null");
        } else if (o instanceof String) {
            writeString((String) o, sb);
        } else if (o instanceof Map) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<String, Object> e : ((Map<String, Object>) o).entrySet()) {
                if (!first) sb.append(',');
                first = false;
                writeString(e.getKey(), sb);
                sb.append(':');
                writeValue(e.getValue(), sb);
            }
            sb.append('}');
        } else if (o instanceof List) {
            sb.append('[');
            boolean first = true;
            for (Object item : (List<?>) o) {
                if (!first) sb.append(',');
                first = false;
                writeValue(item, sb);
            }
            sb.append(']');
        } else if (o instanceof Boolean || o instanceof Number) {
            sb.append(o.toString());
        } else {
            writeString(o.toString(), sb);
        }
    }

    private static void writeString(String s, StringBuilder sb) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
    }

    private static class Parser {
        final String s;
        int i = 0;

        Parser(String s) {
            this.s = s;
        }

        void skipWhitespace() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        Object parseValue() {
            skipWhitespace();
            if (i >= s.length()) return null;
            char c = s.charAt(i);
            if (c == '{') return parseObject();
            if (c == '[') return parseArray();
            if (c == '"') return parseString();
            if (c == 't') {
                i += 4;
                return Boolean.TRUE;
            }
            if (c == 'f') {
                i += 5;
                return Boolean.FALSE;
            }
            if (c == 'n') {
                i += 4;
                return null;
            }
            return parseNumber();
        }

        Map<String, Object> parseObject() {
            Map<String, Object> map = new LinkedHashMap<>();
            i++; // {
            skipWhitespace();
            if (i < s.length() && s.charAt(i) == '}') {
                i++;
                return map;
            }
            while (true) {
                skipWhitespace();
                String key = parseString();
                skipWhitespace();
                if (i < s.length() && s.charAt(i) == ':') i++;
                Object value = parseValue();
                map.put(key, value);
                skipWhitespace();
                if (i < s.length() && s.charAt(i) == ',') {
                    i++;
                    continue;
                }
                break;
            }
            skipWhitespace();
            if (i < s.length() && s.charAt(i) == '}') i++;
            return map;
        }

        List<Object> parseArray() {
            List<Object> list = new ArrayList<>();
            i++; // [
            skipWhitespace();
            if (i < s.length() && s.charAt(i) == ']') {
                i++;
                return list;
            }
            while (true) {
                Object value = parseValue();
                list.add(value);
                skipWhitespace();
                if (i < s.length() && s.charAt(i) == ',') {
                    i++;
                    continue;
                }
                break;
            }
            skipWhitespace();
            if (i < s.length() && s.charAt(i) == ']') i++;
            return list;
        }

        String parseString() {
            i++; // aspas de abertura
            StringBuilder sb = new StringBuilder();
            while (i < s.length() && s.charAt(i) != '"') {
                char c = s.charAt(i);
                if (c == '\\') {
                    i++;
                    char esc = s.charAt(i);
                    switch (esc) {
                        case '"':
                            sb.append('"');
                            break;
                        case '\\':
                            sb.append('\\');
                            break;
                        case '/':
                            sb.append('/');
                            break;
                        case 'n':
                            sb.append('\n');
                            break;
                        case 'r':
                            sb.append('\r');
                            break;
                        case 't':
                            sb.append('\t');
                            break;
                        case 'b':
                            sb.append('\b');
                            break;
                        case 'f':
                            sb.append('\f');
                            break;
                        case 'u':
                            String hex = s.substring(i + 1, i + 5);
                            sb.append((char) Integer.parseInt(hex, 16));
                            i += 4;
                            break;
                        default:
                            sb.append(esc);
                    }
                    i++;
                } else {
                    sb.append(c);
                    i++;
                }
            }
            i++; // aspas de fechamento
            return sb.toString();
        }

        Object parseNumber() {
            int start = i;
            if (i < s.length() && (s.charAt(i) == '-' || s.charAt(i) == '+')) i++;
            boolean isFloat = false;
            while (i < s.length()) {
                char c = s.charAt(i);
                if (Character.isDigit(c)) {
                    i++;
                } else if (c == '.' || c == 'e' || c == 'E' || c == '-' || c == '+') {
                    isFloat = isFloat || c == '.' || c == 'e' || c == 'E';
                    i++;
                } else {
                    break;
                }
            }
            String numStr = s.substring(start, i);
            if (isFloat) return Double.parseDouble(numStr);
            try {
                return Long.parseLong(numStr);
            } catch (NumberFormatException e) {
                return Double.parseDouble(numStr);
            }
        }
    }
}
