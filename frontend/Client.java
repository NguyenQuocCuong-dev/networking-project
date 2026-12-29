package frontend;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.ConnectException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import frontend.dto.RequestLoginDto;

public class Client {
    private static final int port = 8080;
    private static String host = "127.0.0.1";
    private static final String WEB_HOST = "0.0.0.0";
    private static final int WEB_PORT = 3000;
    private static final int MAX_FILE_BYTES = 10 * 1024 * 1024;

    public static void main(String[] args) {
        if (args.length > 0 && !args[0].isBlank()) {
            host = args[0].trim();
        }
        Client client = new Client();

        try {
            HttpServer httpServer = HttpServer.create(new InetSocketAddress(WEB_HOST, WEB_PORT), 0);
            httpServer.setExecutor(Executors.newCachedThreadPool());

            httpServer.createContext("/", exchange -> {
                String path = exchange.getRequestURI().getPath();
                if ("/".equals(path) || "/Login.html".equals(path)) {
                    serveFile(exchange, Path.of("frontend/Login.html"), "text/html; charset=UTF-8");
                } else {
                    sendText(exchange, 404, "Not Found", "text/plain; charset=UTF-8");
                }
            });

            httpServer.createContext("/Login.html",
                    exchange -> serveFile(exchange, Path.of("frontend/Login.html"), "text/html; charset=UTF-8"));

            httpServer.createContext("/main.html",
                    exchange -> serveFile(exchange, Path.of("frontend/main.html"), "text/html; charset=UTF-8"));

            httpServer.createContext("/api/auth", exchange -> handleAuthRequest(exchange, client));
            httpServer.createContext("/api/online", exchange -> handleOnlineRequest(exchange, client));
            httpServer.createContext("/api/logout", exchange -> handleLogoutRequest(exchange, client));
            httpServer.createContext("/api/messages/send", exchange -> handleSendMessageRequest(exchange, client));
            httpServer.createContext("/api/messages", exchange -> handleGetMessagesRequest(exchange, client));
            httpServer.createContext("/api/files/send", exchange -> handleSendFileRequest(exchange, client));
            httpServer.createContext("/api/files/download", exchange -> handleDownloadFileRequest(exchange, client));
            httpServer.createContext("/api/groups/create", exchange -> handleCreateGroupRequest(exchange, client));
            httpServer.createContext("/api/groups", exchange -> handleGetGroupsRequest(exchange, client));
            httpServer.createContext("/api/users", exchange -> handleAllUsersRequest(exchange, client));

            httpServer.start();
            System.out.println("Backend TCP server: " + host + ":" + port);
            System.out.println("Local URL: http://127.0.0.1:" + WEB_PORT + "/Login.html");
            printLanUrls();
        } catch (IOException ex) {
            System.err.println(ex.getMessage());
        }
    }

    private static void printLanUrls() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) {
                    continue;
                }
                Enumeration<InetAddress> addresses = ni.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress addr = addresses.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        System.out.println("LAN URL: http://" + addr.getHostAddress() + ":" + WEB_PORT + "/Login.html");
                    }
                }
            }
        } catch (Exception ignored) {
            // ignore network interface discovery errors
        }
    }

    private static void handleAuthRequest(HttpExchange exchange, Client client) throws IOException {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "POST, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");

        String method = exchange.getRequestMethod();
        if ("OPTIONS".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        if (!"POST".equalsIgnoreCase(method)) {
            sendText(exchange, 405, "Method Not Allowed", "text/plain; charset=UTF-8");
            return;
        }

        String rawBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> params = parseFormBody(rawBody);

        String type = params.getOrDefault("type", "").trim();
        String name = params.getOrDefault("name", "").trim();
        String password = params.getOrDefault("password", "");

        if (!"LOGIN".equals(type) && !"REGISTER".equals(type)) {
            sendText(exchange, 400, "Invalid request type", "text/plain; charset=UTF-8");
            return;
        }

        if (name.isBlank() || password.isBlank()) {
            sendText(exchange, 400, "Vui lòng nhập đầy đủ tên tài khoản và mật khẩu.", "text/plain; charset=UTF-8");
            return;
        }

        if (name.contains("|") || password.contains("|")) {
            sendText(exchange, 400, "Tên tài khoản và mật khẩu không được chứa ký tự '|'.",
                    "text/plain; charset=UTF-8");
            return;
        }

        RequestLoginDto dto = new RequestLoginDto(type, name, password);

        try (Socket socket = new Socket(host, port)) {
            socket.setSoTimeout(5000);
            String serverResponse = client.loginRequestHandle(socket, dto);
            sendText(exchange, 200, serverResponse, "text/plain; charset=UTF-8");
        } catch (ConnectException ex) {
            sendText(exchange, 502, "Không kết nối được tới backend Server (" + host + ":" + port + ")",
                    "text/plain; charset=UTF-8");
        } catch (SocketTimeoutException ex) {
            sendText(exchange, 504,
                    "Backend Server không phản hồi (hãy kiểm tra đã newLine() và flush() bên Server/Controller chưa)",
                    "text/plain; charset=UTF-8");
        } catch (IOException ex) {
            sendText(exchange, 500, "Lỗi kết nối: " + ex.getMessage(), "text/plain; charset=UTF-8");
        }
    }

    private static void handleOnlineRequest(HttpExchange exchange, Client client) throws IOException {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "GET, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");

        String method = exchange.getRequestMethod();
        if ("OPTIONS".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        if (!"GET".equalsIgnoreCase(method)) {
            sendText(exchange, 405, "Method Not Allowed", "text/plain; charset=UTF-8");
            return;
        }

        String rawQuery = exchange.getRequestURI().getRawQuery();
        Map<String, String> params = parseFormBody(rawQuery);
        String user = params.getOrDefault("user", "").trim();

        try (Socket socket = new Socket(host, port)) {
            socket.setSoTimeout(5000);
            List<String> onlineList = client.getOnlineClient(socket, user);
            sendText(exchange, 200, String.join("\n", onlineList), "text/plain; charset=UTF-8");
        } catch (ConnectException ex) {
            sendText(exchange, 502, "Không kết nối được tới backend Server (" + host + ":" + port + ")",
                    "text/plain; charset=UTF-8");
        } catch (SocketTimeoutException ex) {
            sendText(exchange, 504,
                    "Backend Server không phản hồi (hãy kiểm tra đã newLine() và flush() bên Server/Controller chưa)",
                    "text/plain; charset=UTF-8");
        } catch (IOException ex) {
            sendText(exchange, 500, "Lỗi kết nối: " + ex.getMessage(), "text/plain; charset=UTF-8");
        }
    }

    private static void handleLogoutRequest(HttpExchange exchange, Client client) throws IOException {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "POST, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");

        String method = exchange.getRequestMethod();
        if ("OPTIONS".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        if (!"POST".equalsIgnoreCase(method)) {
            sendText(exchange, 405, "Method Not Allowed", "text/plain; charset=UTF-8");
            return;
        }

        String rawBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> params = parseFormBody(rawBody);
        String name = params.getOrDefault("name", "").trim();

        if (name.isBlank() || name.contains("|")) {
            sendText(exchange, 400, "Invalid username", "text/plain; charset=UTF-8");
            return;
        }

        try (Socket socket = new Socket(host, port)) {
            socket.setSoTimeout(5000);
            String serverResponse = client.logoutRequestHandle(socket, name);
            sendText(exchange, 200, serverResponse, "text/plain; charset=UTF-8");
        } catch (ConnectException ex) {
            sendText(exchange, 502, "Không kết nối được tới backend Server (" + host + ":" + port + ")",
                    "text/plain; charset=UTF-8");
        } catch (SocketTimeoutException ex) {
            sendText(exchange, 504,
                    "Backend Server không phản hồi (hãy kiểm tra đã newLine() và flush() bên Server/Controller chưa)",
                    "text/plain; charset=UTF-8");
        } catch (IOException ex) {
            sendText(exchange, 500, "Lỗi kết nối: " + ex.getMessage(), "text/plain; charset=UTF-8");
        }
    }

    private static void handleSendMessageRequest(HttpExchange exchange, Client client) throws IOException {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "POST, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");

        String method = exchange.getRequestMethod();
        if ("OPTIONS".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        if (!"POST".equalsIgnoreCase(method)) {
            sendText(exchange, 405, "Method Not Allowed", "text/plain; charset=UTF-8");
            return;
        }

        String rawBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> params = parseFormBody(rawBody);
        String sender = params.getOrDefault("sender", "").trim();
        String receiver = params.getOrDefault("receiver", "").trim();
        String content = params.getOrDefault("content", "").trim();

        if (sender.isBlank() || sender.contains("|") || receiver.isBlank() || receiver.contains("|")) {
            sendText(exchange, 400, "Người gửi hoặc người nhận không hợp lệ.", "text/plain; charset=UTF-8");
            return;
        }

        if (content.isBlank()) {
            sendText(exchange, 400, "Nội dung tin nhắn không được để trống.", "text/plain; charset=UTF-8");
            return;
        }

        try (Socket socket = new Socket(host, port)) {
            socket.setSoTimeout(5000);
            String serverResponse = client.sendMessageHandle(socket, sender, receiver, content);
            if (serverResponse.startsWith("SEND_OK|")) {
                String[] parts = serverResponse.split("\\|", 3);
                if (parts.length >= 3) {
                    int id;
                    try {
                        id = Integer.parseInt(parts[1].trim());
                    } catch (NumberFormatException ex) {
                        sendText(exchange, 500, "Phản hồi server không hợp lệ: " + serverResponse,
                                "text/plain; charset=UTF-8");
                        return;
                    }
                    String json = String.format("{\"id\":%d,\"timestamp\":\"%s\"}", id, escapeJson(parts[2]));
                    sendText(exchange, 200, json, "application/json; charset=UTF-8");
                    return;
                }
            }
            sendText(exchange, 400, serverResponse, "text/plain; charset=UTF-8");
        } catch (ConnectException ex) {
            sendText(exchange, 502, "Không kết nối được tới backend Server (" + host + ":" + port + ")",
                    "text/plain; charset=UTF-8");
        } catch (SocketTimeoutException ex) {
            sendText(exchange, 504,
                    "Backend Server không phản hồi (hãy kiểm tra đã newLine() và flush() bên Server/Controller chưa)",
                    "text/plain; charset=UTF-8");
        } catch (IOException ex) {
            sendText(exchange, 500, "Lỗi kết nối: " + ex.getMessage(), "text/plain; charset=UTF-8");
        }
    }

    private static void handleGetMessagesRequest(HttpExchange exchange, Client client) throws IOException {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "GET, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");

        String method = exchange.getRequestMethod();
        if ("OPTIONS".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        if (!"GET".equalsIgnoreCase(method)) {
            sendText(exchange, 405, "Method Not Allowed", "text/plain; charset=UTF-8");
            return;
        }

        Map<String, String> params = parseFormBody(exchange.getRequestURI().getRawQuery());
        String user1 = params.getOrDefault("user1", "").trim();
        String user2 = params.getOrDefault("user2", "").trim();
        int afterId = 0;
        try {
            afterId = Integer.parseInt(params.getOrDefault("afterId", "0").trim());
        } catch (NumberFormatException ignored) {
            afterId = 0;
        }

        if (user1.isBlank() || user1.contains("|") || user2.isBlank() || user2.contains("|")) {
            sendText(exchange, 400, "Invalid user parameters", "text/plain; charset=UTF-8");
            return;
        }

        try (Socket socket = new Socket(host, port)) {
            socket.setSoTimeout(5000);
            List<String> lines = client.getMessagesHandle(socket, user1, user2, afterId);
            List<String> items = new ArrayList<>();
            for (String line : lines) {
                String[] parts = line.split("\\|", 7);
                if (parts.length < 7) {
                    continue;
                }
                int id;
                try {
                    id = Integer.parseInt(parts[0].trim());
                } catch (NumberFormatException ignored) {
                    continue;
                }
                String sender = escapeJson(parts[1]);
                String receiver = escapeJson(parts[2]);
                String timestamp = escapeJson(parts[3]);
                String type = escapeJson(parts[4]);
                String filePath = escapeJson(parts[5]);
                String content = escapeJson(unescapeContent(parts[6]));
                items.add(String.format(
                        "{\"id\":%d,\"sender\":\"%s\",\"receiver\":\"%s\",\"timestamp\":\"%s\",\"type\":\"%s\",\"filePath\":\"%s\",\"content\":\"%s\"}",
                        id, sender, receiver, timestamp, type, filePath, content));
            }
            sendText(exchange, 200, "[" + String.join(",", items) + "]", "application/json; charset=UTF-8");
        } catch (ConnectException ex) {
            sendText(exchange, 502, "Không kết nối được tới backend Server (" + host + ":" + port + ")",
                    "text/plain; charset=UTF-8");
        } catch (SocketTimeoutException ex) {
            sendText(exchange, 504,
                    "Backend Server không phản hồi (hãy kiểm tra đã newLine() và flush() bên Server/Controller chưa)",
                    "text/plain; charset=UTF-8");
        } catch (IOException ex) {
            sendText(exchange, 500, "Lỗi kết nối: " + ex.getMessage(), "text/plain; charset=UTF-8");
        }
    }

    private static void handleSendFileRequest(HttpExchange exchange, Client client) throws IOException {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "POST, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");

        String method = exchange.getRequestMethod();
        if ("OPTIONS".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        if (!"POST".equalsIgnoreCase(method)) {
            sendText(exchange, 405, "Method Not Allowed", "text/plain; charset=UTF-8");
            return;
        }

        Map<String, String> params = parseFormBody(exchange.getRequestURI().getRawQuery());
        String sender = params.getOrDefault("sender", "").trim();
        String receiver = params.getOrDefault("receiver", "").trim();
        String fileName = params.getOrDefault("fileName", "").trim();

        if (sender.isBlank() || sender.contains("|") || receiver.isBlank() || receiver.contains("|")) {
            sendText(exchange, 400, "Người gửi hoặc người nhận không hợp lệ.", "text/plain; charset=UTF-8");
            return;
        }

        if (fileName.isBlank() || fileName.contains("|")) {
            sendText(exchange, 400, "Tên file không hợp lệ.", "text/plain; charset=UTF-8");
            return;
        }

        byte[] fileBytes = exchange.getRequestBody().readAllBytes();
        if (fileBytes.length == 0) {
            sendText(exchange, 400, "File rỗng.", "text/plain; charset=UTF-8");
            return;
        }
        if (fileBytes.length > MAX_FILE_BYTES) {
            sendText(exchange, 413, "File vượt quá giới hạn 10 MB.", "text/plain; charset=UTF-8");
            return;
        }

        try (Socket socket = new Socket(host, port)) {
            socket.setSoTimeout(15000);
            String serverResponse = client.sendFileHandle(socket, sender, receiver, fileName, fileBytes);
            if (serverResponse.startsWith("SEND_FILE_OK|")) {
                String[] parts = serverResponse.split("\\|", 5);
                if (parts.length >= 5) {
                    int id;
                    try {
                        id = Integer.parseInt(parts[1].trim());
                    } catch (NumberFormatException ex) {
                        sendText(exchange, 500, "Phản hồi server không hợp lệ: " + serverResponse,
                                "text/plain; charset=UTF-8");
                        return;
                    }
                    String json = String.format(
                            "{\"id\":%d,\"type\":\"FILE\",\"content\":\"%s\",\"filePath\":\"%s\",\"timestamp\":\"%s\"}",
                            id, escapeJson(parts[3]), escapeJson(parts[4]), escapeJson(parts[2]));
                    sendText(exchange, 200, json, "application/json; charset=UTF-8");
                    return;
                }
            }
            sendText(exchange, 400, serverResponse, "text/plain; charset=UTF-8");
        } catch (ConnectException ex) {
            sendText(exchange, 502, "Không kết nối được tới backend Server (" + host + ":" + port + ")",
                    "text/plain; charset=UTF-8");
        } catch (SocketTimeoutException ex) {
            sendText(exchange, 504,
                    "Backend Server không phản hồi (hãy kiểm tra đã newLine() và flush() bên Server/Controller chưa)",
                    "text/plain; charset=UTF-8");
        } catch (IOException ex) {
            sendText(exchange, 500, "Lỗi kết nối: " + ex.getMessage(), "text/plain; charset=UTF-8");
        }
    }

    private static void handleDownloadFileRequest(HttpExchange exchange, Client client) throws IOException {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "GET, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");

        String method = exchange.getRequestMethod();
        if ("OPTIONS".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        if (!"GET".equalsIgnoreCase(method)) {
            sendText(exchange, 405, "Method Not Allowed", "text/plain; charset=UTF-8");
            return;
        }

        Map<String, String> params = parseFormBody(exchange.getRequestURI().getRawQuery());
        int id;
        try {
            id = Integer.parseInt(params.getOrDefault("id", "").trim());
        } catch (NumberFormatException ex) {
            sendText(exchange, 400, "Invalid file id", "text/plain; charset=UTF-8");
            return;
        }
        boolean forceDownload = "1".equals(params.get("download"));

        try (Socket socket = new Socket(host, port)) {
            socket.setSoTimeout(15000);
            String serverResponse = client.downloadFileHandle(socket, id);
            if (!serverResponse.startsWith("FILE_DATA|")) {
                sendText(exchange, 404, serverResponse, "text/plain; charset=UTF-8");
                return;
            }
            String[] parts = serverResponse.split("\\|", 3);
            if (parts.length < 3) {
                sendText(exchange, 500, "Invalid file response from server", "text/plain; charset=UTF-8");
                return;
            }

            String fileName = parts[1];
            byte[] fileBytes = Base64.getDecoder().decode(parts[2]);

            String contentType = null;
            try {
                contentType = Files.probeContentType(Path.of(fileName));
            } catch (Exception ignored) {
                contentType = null;
            }
            if (contentType == null || contentType.isBlank()) {
                contentType = "application/octet-stream";
            }

            String asciiFallback = fileName.replaceAll("[^\\x20-\\x7E]", "_")
                    .replace("\"", "_")
                    .replace("\\", "_")
                    .replace(";", "_");
            String encodedName = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
            String disposition = (forceDownload ? "attachment" : "inline")
                    + "; filename=\"" + asciiFallback + "\"; filename*=UTF-8''" + encodedName;

            headers.set("Content-Type", contentType);
            headers.set("Content-Disposition", disposition);
            exchange.sendResponseHeaders(200, fileBytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(fileBytes);
            }
        } catch (ConnectException ex) {
            sendText(exchange, 502, "Không kết nối được tới backend Server (" + host + ":" + port + ")",
                    "text/plain; charset=UTF-8");
        } catch (SocketTimeoutException ex) {
            sendText(exchange, 504,
                    "Backend Server không phản hồi (hãy kiểm tra đã newLine() và flush() bên Server/Controller chưa)",
                    "text/plain; charset=UTF-8");
        } catch (IOException | IllegalArgumentException ex) {
            sendText(exchange, 500, "Lỗi tải file: " + ex.getMessage(), "text/plain; charset=UTF-8");
        }
    }

    private static void handleCreateGroupRequest(HttpExchange exchange, Client client) throws IOException {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "POST, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");

        String method = exchange.getRequestMethod();
        if ("OPTIONS".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        if (!"POST".equalsIgnoreCase(method)) {
            sendText(exchange, 405, "Method Not Allowed", "text/plain; charset=UTF-8");
            return;
        }

        String rawBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> params = parseFormBody(rawBody);
        String creator = params.getOrDefault("creator", "").trim();
        String name = params.getOrDefault("name", "").trim();
        String members = params.getOrDefault("members", "").trim();

        if (creator.isBlank() || creator.contains("|")) {
            sendText(exchange, 400, "Tài khoản người tạo không hợp lệ.", "text/plain; charset=UTF-8");
            return;
        }
        if (name.isBlank() || name.contains("|")) {
            sendText(exchange, 400, "Tên nhóm không được trống và không chứa ký tự '|'.", "text/plain; charset=UTF-8");
            return;
        }
        if (members.isBlank() || members.contains("|")) {
            sendText(exchange, 400, "Vui lòng chọn ít nhất 1 thành viên hợp lệ.", "text/plain; charset=UTF-8");
            return;
        }

        try (Socket socket = new Socket(host, port)) {
            socket.setSoTimeout(5000);
            String serverResponse = client.createGroupHandle(socket, creator, name, members);
            if (serverResponse.startsWith("CREATE_GROUP_OK|")) {
                String[] parts = serverResponse.split("\\|", 4);
                if (parts.length >= 4) {
                    int id = Integer.parseInt(parts[1].trim());
                    String groupName = unescapeContent(parts[2]);
                    int memberCount = Integer.parseInt(parts[3].trim());
                    String json = String.format(
                            "{\"id\":%d,\"key\":\"GROUP:%d\",\"name\":\"%s\",\"memberCount\":%d}",
                            id, id, escapeJson(groupName), memberCount);
                    sendText(exchange, 200, json, "application/json; charset=UTF-8");
                    return;
                }
            }
            String message = serverResponse.startsWith("CREATE_GROUP_FAIL|")
                    ? serverResponse.substring("CREATE_GROUP_FAIL|".length())
                    : serverResponse;
            sendText(exchange, 400, message, "text/plain; charset=UTF-8");
        } catch (ConnectException ex) {
            sendText(exchange, 502, "Không kết nối được tới backend Server (" + host + ":" + port + ")",
                    "text/plain; charset=UTF-8");
        } catch (SocketTimeoutException ex) {
            sendText(exchange, 504,
                    "Backend Server không phản hồi (hãy kiểm tra đã newLine() và flush() bên Server/Controller chưa)",
                    "text/plain; charset=UTF-8");
        } catch (IOException | NumberFormatException ex) {
            sendText(exchange, 500, "Lỗi tạo nhóm: " + ex.getMessage(), "text/plain; charset=UTF-8");
        }
    }

    private static void handleGetGroupsRequest(HttpExchange exchange, Client client) throws IOException {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "GET, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");

        String method = exchange.getRequestMethod();
        if ("OPTIONS".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        if (!"GET".equalsIgnoreCase(method)) {
            sendText(exchange, 405, "Method Not Allowed", "text/plain; charset=UTF-8");
            return;
        }

        Map<String, String> params = parseFormBody(exchange.getRequestURI().getRawQuery());
        String user = params.getOrDefault("user", "").trim();
        if (user.isBlank() || user.contains("|")) {
            sendText(exchange, 200, "[]", "application/json; charset=UTF-8");
            return;
        }

        try (Socket socket = new Socket(host, port)) {
            socket.setSoTimeout(5000);
            List<String> lines = client.getGroupsHandle(socket, user);
            List<String> items = new ArrayList<>();
            for (String line : lines) {
                String[] parts = line.split("\\|", 4);
                if (parts.length < 4) {
                    continue;
                }
                int id;
                int memberCount;
                try {
                    id = Integer.parseInt(parts[0].trim());
                    memberCount = Integer.parseInt(parts[2].trim());
                } catch (NumberFormatException ignored) {
                    continue;
                }
                String name = escapeJson(unescapeContent(parts[1]));
                List<String> memberJson = new ArrayList<>();
                if (!parts[3].isBlank()) {
                    for (String m : parts[3].split(",")) {
                        String trimmed = m.trim();
                        if (!trimmed.isEmpty()) {
                            memberJson.add("\"" + escapeJson(trimmed) + "\"");
                        }
                    }
                }
                items.add(String.format(
                        "{\"id\":%d,\"key\":\"GROUP:%d\",\"name\":\"%s\",\"memberCount\":%d,\"members\":[%s]}",
                        id, id, name, memberCount, String.join(",", memberJson)));
            }
            sendText(exchange, 200, "[" + String.join(",", items) + "]", "application/json; charset=UTF-8");
        } catch (ConnectException ex) {
            sendText(exchange, 502, "Không kết nối được tới backend Server (" + host + ":" + port + ")",
                    "text/plain; charset=UTF-8");
        } catch (SocketTimeoutException ex) {
            sendText(exchange, 504,
                    "Backend Server không phản hồi (hãy kiểm tra đã newLine() và flush() bên Server/Controller chưa)",
                    "text/plain; charset=UTF-8");
        } catch (IOException ex) {
            sendText(exchange, 500, "Lỗi lấy danh sách nhóm: " + ex.getMessage(), "text/plain; charset=UTF-8");
        }
    }

    private static void handleAllUsersRequest(HttpExchange exchange, Client client) throws IOException {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "GET, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");

        String method = exchange.getRequestMethod();
        if ("OPTIONS".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        if (!"GET".equalsIgnoreCase(method)) {
            sendText(exchange, 405, "Method Not Allowed", "text/plain; charset=UTF-8");
            return;
        }

        try (Socket socket = new Socket(host, port)) {
            socket.setSoTimeout(5000);
            List<String> list = client.getAllUsersHandle(socket);
            sendText(exchange, 200, String.join("\n", list), "text/plain; charset=UTF-8");
        } catch (ConnectException ex) {
            sendText(exchange, 502, "Không kết nối được tới backend Server (" + host + ":" + port + ")",
                    "text/plain; charset=UTF-8");
        } catch (SocketTimeoutException ex) {
            sendText(exchange, 504,
                    "Backend Server không phản hồi (hãy kiểm tra đã newLine() và flush() bên Server/Controller chưa)",
                    "text/plain; charset=UTF-8");
        } catch (IOException ex) {
            sendText(exchange, 500, "Lỗi lấy danh sách tài khoản: " + ex.getMessage(), "text/plain; charset=UTF-8");
        }
    }

    private static void serveFile(HttpExchange exchange, Path filePath, String contentType) throws IOException {
        if (!Files.exists(filePath)) {
            sendText(exchange, 404, "Not Found: " + filePath, "text/plain; charset=UTF-8");
            return;
        }

        byte[] content = Files.readAllBytes(filePath);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(200, content.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(content);
        }
    }

    private static void sendText(HttpExchange exchange, int statusCode, String message, String contentType)
            throws IOException {
        byte[] bytes = message.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static Map<String, String> parseFormBody(String body) {
        Map<String, String> result = new HashMap<>();
        if (body == null || body.isEmpty()) {
            return result;
        }

        for (String pair : body.split("&")) {
            int idx = pair.indexOf('=');
            if (idx >= 0) {
                String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String value = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                result.put(key, value);
            }
        }
        return result;
    }

    private String loginRequestHandle(Socket socket, RequestLoginDto dto) throws IOException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

        String packet = String.format("%s|%s|%s", dto.type(), dto.name(), dto.password());
        writer.write(packet);
        writer.newLine();
        writer.flush();

        String response = reader.readLine();
        return response != null ? response : "No response from server";
    }

    private List<String> getOnlineClient(Socket socket, String username) throws IOException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

        String packet = (username != null && !username.isBlank() && !username.contains("|"))
                ? "REQUEST_ONLINE|" + username
                : "REQUEST_ONLINE|";
        writer.write(packet);
        writer.newLine();
        writer.flush();

        List<String> onlineList = new ArrayList<>();
        String line;
        while ((line = reader.readLine()) != null) {
            if ("END".equals(line)) {
                break;
            }
            onlineList.add(line);
        }
        return onlineList;
    }

    private String logoutRequestHandle(Socket socket, String username) throws IOException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

        writer.write("LOGOUT|" + username);
        writer.newLine();
        writer.flush();

        String response = reader.readLine();
        return response != null ? response : "No response from server";
    }

    private String sendMessageHandle(Socket socket, String sender, String receiver, String content) throws IOException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

        String packet = String.format("SEND_MESSAGE|%s|%s|%s", sender, receiver, escapeContent(content));
        writer.write(packet);
        writer.newLine();
        writer.flush();

        String response = reader.readLine();
        return response != null ? response : "SEND_FAIL|No response from server";
    }

    private List<String> getMessagesHandle(Socket socket, String user1, String user2, int afterId) throws IOException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

        String packet = String.format("GET_MESSAGES|%s|%s|%d", user1, user2, afterId);
        writer.write(packet);
        writer.newLine();
        writer.flush();

        List<String> lines = new ArrayList<>();
        String line;
        while ((line = reader.readLine()) != null) {
            if ("END".equals(line)) {
                break;
            }
            lines.add(line);
        }
        return lines;
    }

    private String sendFileHandle(Socket socket, String sender, String receiver, String fileName, byte[] fileBytes)
            throws IOException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

        String base64 = Base64.getEncoder().encodeToString(fileBytes);
        String packet = String.format("SEND_FILE|%s|%s|%s|%s", sender, receiver, fileName, base64);
        writer.write(packet);
        writer.newLine();
        writer.flush();

        String response = reader.readLine();
        return response != null ? response : "SEND_FAIL|No response from server";
    }

    private String downloadFileHandle(Socket socket, int messageId) throws IOException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

        writer.write("DOWNLOAD_FILE|" + messageId);
        writer.newLine();
        writer.flush();

        String response = reader.readLine();
        return response != null ? response : "FILE_FAIL|No response from server";
    }

    private String createGroupHandle(Socket socket, String creator, String name, String members) throws IOException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

        String packet = String.format("CREATE_GROUP|%s|%s|%s", creator, escapeContent(name), members);
        writer.write(packet);
        writer.newLine();
        writer.flush();

        String response = reader.readLine();
        return response != null ? response : "CREATE_GROUP_FAIL|No response from server";
    }

    private List<String> getGroupsHandle(Socket socket, String username) throws IOException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

        writer.write("GET_GROUPS|" + username);
        writer.newLine();
        writer.flush();

        List<String> lines = new ArrayList<>();
        String line;
        while ((line = reader.readLine()) != null) {
            if ("END".equals(line)) {
                break;
            }
            lines.add(line);
        }
        return lines;
    }

    private List<String> getAllUsersHandle(Socket socket) throws IOException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

        writer.write("REQUEST_ALL_USERS|");
        writer.newLine();
        writer.flush();

        List<String> lines = new ArrayList<>();
        String line;
        while ((line = reader.readLine()) != null) {
            if ("END".equals(line)) {
                break;
            }
            lines.add(line);
        }
        return lines;
    }

    private static String escapeContent(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            switch (ch) {
                case '\\' -> sb.append("\\\\");
                case '|' -> sb.append("\\|");
                case '\r' -> {
                    // ignore carriage return
                }
                case '\n' -> sb.append("\\n");
                default -> sb.append(ch);
            }
        }
        return sb.toString();
    }

    private static String unescapeContent(String escaped) {
        if (escaped == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(escaped.length());
        for (int i = 0; i < escaped.length(); i++) {
            char ch = escaped.charAt(i);
            if (ch == '\\' && i + 1 < escaped.length()) {
                char next = escaped.charAt(i + 1);
                switch (next) {
                    case '\\' -> {
                        sb.append('\\');
                        i++;
                    }
                    case '|' -> {
                        sb.append('|');
                        i++;
                    }
                    case 'n' -> {
                        sb.append('\n');
                        i++;
                    }
                    default -> sb.append(ch);
                }
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    private static String escapeJson(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            switch (ch) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        sb.append(String.format("\\u%04x", (int) ch));
                    } else {
                        sb.append(ch);
                    }
                }
            }
        }
        return sb.toString();
    }

}
