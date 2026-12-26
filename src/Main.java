import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Executors;

public class Main {
    static final PaymentService service = new PaymentService();
    static String json(Object value) {
        if (value == null) return "null";
        if (value instanceof Number || value instanceof Boolean) return value.toString();
        if (value instanceof Map<?,?> m) {
            var parts = new ArrayList<String>();
            m.forEach((k,v) -> parts.add(json(k.toString()) + ":" + json(v)));
            return "{" + String.join(",", parts) + "}";
        }
        if (value instanceof Iterable<?> items) {
            var parts = new ArrayList<String>();
            items.forEach(v -> parts.add(json(v)));
            return "[" + String.join(",", parts) + "]";
        }
        String s = value.toString();
        var b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 32) b.append(String.format("\\u%04x", (int)c));
            else b.append(c);
        }
        return b.append('"').toString();
    }
    static void send(HttpExchange x, int status, String type, byte[] body) throws IOException {
        x.getResponseHeaders().set("Content-Type", type);
        x.sendResponseHeaders(status, body.length);
        try (var out = x.getResponseBody()) { out.write(body); }
    }
    static void reply(HttpExchange x, int status, Object body) throws IOException {
        send(x, status, "application/json; charset=utf-8", json(body).getBytes(StandardCharsets.UTF_8));
    }
    static Map<String,String> form(HttpExchange x) throws IOException {
        String body = new String(x.getRequestBody().readNBytes(8192), StandardCharsets.UTF_8);
        var map = new HashMap<String,String>();
        for (String pair : body.split("&")) {
            String[] kv = pair.split("=", 2);
            map.put(URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
                kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "");
        }
        return map;
    }
    public static void main(String[] args) throws Exception {
        service.pay("seed1", "cafe@orbit", new WalletDomain.Money(24500), "Coffee & snacks", false);
        service.pay("seed2", "maya@orbit", new WalletDomain.Money(125000), "Project share", false);
        service.pay("seed3", "arjun@orbit", new WalletDomain.Money(68000), "Books", false);
        String hostedPort = System.getenv("PORT");

int port = args.length > 0
    ? Integer.parseInt(args[0])
    : hostedPort != null ? Integer.parseInt(hostedPort) : 8080;

String host = hostedPort != null ? "0.0.0.0" : "127.0.0.1";

var server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.createContext("/", x -> {
            try {
                String path = x.getRequestURI().getPath();
                String method = x.getRequestMethod();
                if (path.equals("/api/state") && method.equals("GET")) { reply(x, 200, service.snapshot()); return; }
                if (path.equals("/api/pay") && method.equals("POST")) {
                    var f = form(x);
                    service.pay(f.getOrDefault("key",""), f.getOrDefault("to",""),
                        WalletDomain.Money.rupees(f.getOrDefault("amount","")), f.getOrDefault("note",""),
                        Boolean.parseBoolean(f.getOrDefault("timeout","false")));
                    reply(x, 200, service.snapshot()); return;
                }
                if (path.equals("/api/resolve") && method.equals("POST")) {
                    var f = form(x); service.resolve(f.getOrDefault("id",""), Boolean.parseBoolean(f.getOrDefault("reverse","false")));
                    reply(x, 200, service.snapshot()); return;
                }
                String file = switch(path) { case "/" -> "index.html"; case "/app.js" -> "app.js"; case "/style.css" -> "style.css"; default -> ""; };
                if (!method.equals("GET") || file.isEmpty()) { reply(x, 404, Map.of("error","Page not found")); return; }
                String type = file.endsWith(".css") ? "text/css" : file.endsWith(".js") ? "text/javascript" : "text/html";
                send(x, 200, type + "; charset=utf-8", Files.readAllBytes(Path.of("web", file)));
            } catch (IllegalArgumentException e) { reply(x, 400, Map.of("error", e.getMessage())); }
              catch (Exception e) { e.printStackTrace(); reply(x, 500, Map.of("error","Unable to complete request")); }
        });
        server.setExecutor(Executors.newFixedThreadPool(8)); server.start();
        System.out.println("Orbit Wallet is running at http://127.0.0.1:" + port);
    }
}
