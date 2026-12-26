package demo;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * A tiny made-up patient portal to run generated tests against, since the hackathon portal is private. It can be
 * started with one deliberate bug, which shows whether the generated tests would catch it.
 */
public final class DemoPortal implements AutoCloseable {

    public enum Bug {
        NONE, SEARCH_IGNORES_TEXT, SEARCH_FINDS_NOTHING, LOGIN_ACCEPTS_ANYONE, LOGIN_ALWAYS_FAILS, NO_EMPTY_FIELD_ERROR,
        MESSAGES_LINK_WRONG_PAGE, DASHBOARD_EMPTY, LOGOUT_DOES_NOTHING, MENU_LINK_MISSING, SPECIAL_CHARACTERS_CRASH
    }

    private static final List<String> PATIENTS = List.of("TestFirst TestLast", "TestFirst Kumar", "Asha TestLast",
            "John Doe", "John Mathew", "Priya Nair");

    private final HttpServer server;
    private final Bug bug;

    public DemoPortal(int port, Bug bug) throws IOException {
        this.bug = bug;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.setExecutor(Executors.newCachedThreadPool(r -> {
            Thread thread = new Thread(r, "portal");
            thread.setDaemon(true);
            return thread;
        }));
        server.createContext("/", this::handle);
        server.start();
    }

    public String url() { return "http://localhost:" + server.getAddress().getPort(); }

    @Override public void close() { server.stop(0); }

    public static void main(String[] args) throws IOException {
        Bug bug = args.length > 0 ? Bug.valueOf(args[0]) : Bug.NONE;
        System.out.println("Demo portal on " + new DemoPortal(8080, bug).url() + "/login (bug: " + bug + "). Press Ctrl+C to stop.");
        try {
            Thread.currentThread().join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void handle(HttpExchange request) throws IOException {
        String path = request.getRequestURI().getPath();
        String cookies = String.valueOf(request.getRequestHeaders().getFirst("Cookie"));
        boolean signedIn = cookies.contains("session=yes");
        try (request) {
            switch (path) {
                case "/login" -> login(request);
                case "/logout" -> {
                    if (bug == Bug.LOGOUT_DOES_NOTHING) { redirect(request, "/patients"); return; }
                    request.getResponseHeaders().add("Set-Cookie", "session=; Path=/; Max-Age=0");
                    redirect(request, "/login");
                }
                case "/patients", "/messages", "/dashboard", "/api/patients" -> {
                    if (!signedIn) { redirect(request, "/login"); return; }
                    if (path.equals("/api/patients")) search(request);
                    else html(request, page(path.substring(1)));
                }
                default -> redirect(request, "/login");
            }
        }
    }

    private void login(HttpExchange request) throws IOException {
        String error = "";
        if (request.getRequestMethod().equals("POST")) {
            Map<String, String> form = parse(new String(request.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String user = form.getOrDefault("username", ""), password = form.getOrDefault("password", "");
            boolean valid = user.equals("test_user") && password.equals("test_password");
            if (bug == Bug.LOGIN_ACCEPTS_ANYONE) valid = !user.isEmpty();
            if (bug == Bug.LOGIN_ALWAYS_FAILS) valid = false;
            if (valid) {
                request.getResponseHeaders().add("Set-Cookie", "session=yes; Path=/; HttpOnly");
                redirect(request, "/patients");
                return;
            }
            if (user.isEmpty() || password.isEmpty()) {
                if (bug != Bug.NO_EMPTY_FIELD_ERROR) error = "<p id='requiredError' role='alert'>Enter your username and password.</p>";
            } else {
                error = "<p id='loginError' role='alert'>Wrong username or password.</p>";
            }
        }
        html(request, layout("Login", """
                <form id='loginForm' method='post' action='/login'>
                <label>Username <input id='cmusername' name='username'></label>
                <label>Password <input id='cmpassword' name='password' type='password'></label>
                <button type='submit'>Log in</button></form>""" + error));
    }

    private void search(HttpExchange request) throws IOException {
        String query = parse(String.valueOf(request.getRequestURI().getRawQuery())).getOrDefault("q", "").toLowerCase().trim();
        if (bug == Bug.SPECIAL_CHARACTERS_CRASH && !query.matches("[a-z ]*")) { send(request, 500, "text/plain", ""); return; }
        String rows = PATIENTS.stream()
                .filter(p -> bug == Bug.SEARCH_IGNORES_TEXT
                        || bug != Bug.SEARCH_FINDS_NOTHING && Arrays.stream(query.split("\\s+")).allMatch(p.toLowerCase()::contains))
                .collect(Collectors.joining("\n"));
        send(request, 200, "text/plain", rows);
    }

    private String page(String name) {
        String menu = "<nav>" + link("patients", "Patients") + (bug == Bug.MENU_LINK_MISSING ? "" : link("dashboard", "Dashboard"))
                + link("messages", "Messages") + "<a id='logout' href='/logout'>Log out</a></nav>";
        return switch (name) {
            case "patients" -> layout("Patient List", menu + """
                    <input id='NameSearch' aria-label='Search patients'><button id='searchButton' type='button'>Search</button>
                    <div id='status'></div><ul id='results'></ul>
                    <script>
                    document.getElementById('searchButton').onclick = async () => {
                      const list = document.getElementById('results'), status = document.getElementById('status');
                      const reply = await fetch('/api/patients?q=' + encodeURIComponent(document.getElementById('NameSearch').value));
                      list.replaceChildren(); status.replaceChildren();
                      if (!reply.ok) { const p = document.createElement('p'); p.className = 'server-error'; p.textContent = 'Something went wrong.'; status.append(p); return; }
                      for (const name of (await reply.text()).split('\\n').filter(Boolean)) { const li = document.createElement('li'); li.textContent = name; list.append(li); }
                    };
                    </script>""");
            case "messages" -> layout("Messages", menu + "<textarea id='messageText' aria-label='Message'></textarea><button id='sendButton' type='button'>Send</button>");
            default -> layout("Dashboard", menu + (bug == Bug.DASHBOARD_EMPTY ? "" : "<p id='summary'>" + PATIENTS.size() + " patients</p>"));
        };
    }

    private String link(String page, String text) {
        String target = bug == Bug.MESSAGES_LINK_WRONG_PAGE && page.equals("messages") ? "patients" : page;
        return "<a data-page='" + page + "' href='/" + target + "'>" + text + "</a> ";
    }

    private static String layout(String title, String body) {
        return "<!DOCTYPE html><html lang='en'><meta charset='utf-8'><title>" + title + " | Demo portal</title>"
                + "<style>body{font:16px system-ui;margin:2rem;max-width:40rem}nav a{margin-right:1rem}label{display:block;margin:.5rem 0}</style>"
                + "<h1>" + title + "</h1>" + body + "</html>";
    }

    private static Map<String, String> parse(String form) {
        return Arrays.stream(form.split("&")).map(pair -> pair.split("=", 2)).filter(pair -> pair.length == 2)
                .collect(Collectors.toMap(pair -> pair[0], pair -> URLDecoder.decode(pair[1], StandardCharsets.UTF_8), (a, b) -> b));
    }

    private static void html(HttpExchange request, String body) throws IOException { send(request, 200, "text/html", body); }

    private static void redirect(HttpExchange request, String to) throws IOException {
        request.getResponseHeaders().add("Location", to);
        request.sendResponseHeaders(303, -1);
    }

    private static void send(HttpExchange request, int status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        request.getResponseHeaders().add("Content-Type", type + "; charset=utf-8");
        request.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) request.getResponseBody().write(bytes);
    }
}
