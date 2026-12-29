package backend.server;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import backend.server.Model.Client;
import backend.server.Model.Message;
import backend.server.dbHelper.ClientDbHelper;
import backend.server.dbHelper.GroupDbHelper;
import backend.server.dbHelper.MessageDbHelper;
import backend.server.dto.CreateGroupRequestDto;
import backend.server.dto.DownloadFileRequestDto;
import backend.server.dto.GetGroupsRequestDto;
import backend.server.dto.GetMessagesRequestDto;
import backend.server.dto.Request;
import backend.server.dto.RequestAllUsersDto;
import backend.server.dto.RequestOnlineDto;
import backend.server.dto.ResponseOnlineClient;
import backend.server.dto.LoginRequestDto;
import backend.server.dto.LogoutRequestDto;
import backend.server.dto.RegisterRequestDto;
import backend.server.dto.SendFileRequestDto;
import backend.server.dto.SendMessageRequestDto;

public class Server {
    private static final int port = 8080;
    private static final String host = "192.168.1.33";
    private static final long ONLINE_TIMEOUT_MS = 10_000L;
    private static final List<Client> onl = new CopyOnWriteArrayList<>();
    private static final ConcurrentHashMap<String, Long> lastSeen = new ConcurrentHashMap<>();

    public static void main(String[] args) {
        ClientDbHelper clientDB = ClientDbHelper.getInstance();
        MessageDbHelper messageDB = MessageDbHelper.getInstance();
        GroupDbHelper groupDB = GroupDbHelper.getInstance();
        Controller controller = new Controller();
        httpServlet(clientDB, messageDB, groupDB, controller);
    }

    public static void httpServlet(ClientDbHelper clientDB, MessageDbHelper messageDB, GroupDbHelper groupDB,
            Controller controller) {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            while (true) {
                Socket clientSocket = serverSocket.accept();
                Thread t = new Thread(() -> dispatcherServlet(clientDB, messageDB, groupDB, controller, clientSocket));
                t.start();
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void dispatcherServlet(ClientDbHelper clientDB, MessageDbHelper messageDB, GroupDbHelper groupDB,
            Controller controller, Socket clientSocket) {
        System.out.println("Client connected: " + clientSocket.getInetAddress().getHostAddress());

        try (clientSocket) {
            BufferedReader socketReader = new BufferedReader(
                    new InputStreamReader(clientSocket.getInputStream(), StandardCharsets.UTF_8));
            BufferedWriter sockWriter = new BufferedWriter(
                    new OutputStreamWriter(clientSocket.getOutputStream(), StandardCharsets.UTF_8));

            String line = socketReader.readLine();
            if (line == null) {
                return;
            }
            Request request = jsonPrase(line);

            if (request instanceof LoginRequestDto logReq) {
                Client client = controller.handleLogin(clientDB, logReq, sockWriter);
                addOnlineClient(client);
            }

            if (request instanceof RegisterRequestDto regReq) {
                Client client = controller.handleRegister(clientDB, regReq, sockWriter);
                addOnlineClient(client);
            }

            if (request instanceof RequestOnlineDto onReq) {
                touchOnlineClient(clientDB, onReq.getUsername());
                pruneInactiveClients();
                for (Client onClient : onl) {
                    sockWriter.write(new ResponseOnlineClient(onClient).toResponse());
                    sockWriter.newLine();
                }
                sockWriter.write("END");
                sockWriter.newLine();
                sockWriter.flush();
            }

            if (request instanceof LogoutRequestDto logoutReq) {
                removeOnlineClient(logoutReq.getUsername());
                sockWriter.write("Logout success");
                sockWriter.newLine();
                sockWriter.flush();
            }

            if (request instanceof SendMessageRequestDto sendReq) {
                controller.handleSendMessage(clientDB, messageDB, groupDB, sendReq, sockWriter);
            }

            if (request instanceof GetMessagesRequestDto getReq) {
                controller.handleGetMessages(messageDB, groupDB, getReq, sockWriter);
            }

            if (request instanceof SendFileRequestDto sendFileReq) {
                controller.handleSendFile(clientDB, messageDB, groupDB, sendFileReq, sockWriter);
            }

            if (request instanceof DownloadFileRequestDto dlReq) {
                controller.handleDownloadFile(messageDB, dlReq, sockWriter);
            }

            if (request instanceof CreateGroupRequestDto createGroupReq) {
                controller.handleCreateGroup(clientDB, groupDB, createGroupReq, sockWriter);
            }

            if (request instanceof GetGroupsRequestDto getGroupsReq) {
                controller.handleGetGroups(groupDB, getGroupsReq, sockWriter);
            }

            if (request instanceof RequestAllUsersDto) {
                controller.handleGetAllUsers(clientDB, sockWriter);
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void addOnlineClient(Client client) {
        if (client == null || client.getName() == null) {
            return;
        }
        lastSeen.put(client.getName(), System.currentTimeMillis());
        boolean exists = onl.stream().anyMatch(c -> c.getName().equals(client.getName()));
        if (!exists) {
            onl.add(client);
        }
    }

    private static void removeOnlineClient(String username) {
        if (username == null || username.isBlank()) {
            return;
        }
        lastSeen.remove(username);
        onl.removeIf(c -> username.equals(c.getName()));
    }

    private static void touchOnlineClient(ClientDbHelper clientDB, String username) {
        if (username == null || username.isBlank()) {
            return;
        }
        boolean exists = onl.stream().anyMatch(c -> username.equals(c.getName()));
        if (exists) {
            lastSeen.put(username, System.currentTimeMillis());
            return;
        }
        Client client = clientDB.getClient(username);
        if (client != null) {
            addOnlineClient(client);
        }
    }

    private static void pruneInactiveClients() {
        long now = System.currentTimeMillis();
        for (Client client : onl) {
            String name = client.getName();
            Long seen = name != null ? lastSeen.get(name) : null;
            if (seen == null || now - seen > ONLINE_TIMEOUT_MS) {
                if (name != null) {
                    lastSeen.remove(name);
                }
                onl.remove(client);
            }
        }
    }

    private static Request jsonPrase(String input) {
        if (input.startsWith("SEND_FILE|")) {
            String[] parts = input.split("\\|", 5);
            if (parts.length >= 5) {
                return new SendFileRequestDto(parts[1].trim(), parts[2].trim(), parts[3].trim(), parts[4]);
            }
            return new Request();
        }

        String[] value = input.split("\\|", 4);

        if (value[0].equals("DOWNLOAD_FILE") && value.length >= 2) {
            int messageId = -1;
            try {
                messageId = Integer.parseInt(value[1].trim());
            } catch (NumberFormatException ignored) {
                messageId = -1;
            }
            return new DownloadFileRequestDto(messageId);
        }

        if (value[0].equals("LOGIN") && value.length >= 3) {
            return new LoginRequestDto(value[0], value[1], value[2]);
        }

        if (value[0].equals("REGISTER") && value.length >= 3) {
            return new RegisterRequestDto(value[0], value[1], value[2]);
        }

        if (value[0].equals("REQUEST_ONLINE")) {
            String username = value.length > 1 ? value[1].trim() : null;
            return new RequestOnlineDto(username);
        }

        if (value[0].equals("LOGOUT")) {
            String username = value.length > 1 ? value[1].trim() : null;
            return new LogoutRequestDto(username);
        }

        if (value[0].equals("SEND_MESSAGE") && value.length >= 4) {
            return new SendMessageRequestDto(value[1].trim(), value[2].trim(), Message.unescapeContent(value[3]));
        }

        if (value[0].equals("GET_MESSAGES") && value.length >= 3) {
            int afterId = 0;
            if (value.length >= 4) {
                try {
                    afterId = Integer.parseInt(value[3].trim());
                } catch (NumberFormatException ignored) {
                    afterId = 0;
                }
            }
            return new GetMessagesRequestDto(value[1].trim(), value[2].trim(), afterId);
        }

        if (value[0].equals("CREATE_GROUP") && value.length >= 4) {
            List<String> members = new ArrayList<>();
            if (!value[3].isBlank()) {
                for (String member : value[3].split(",")) {
                    String trimmed = member.trim();
                    if (!trimmed.isEmpty()) {
                        members.add(trimmed);
                    }
                }
            }
            return new CreateGroupRequestDto(value[1].trim(), Message.unescapeContent(value[2]), members);
        }

        if (value[0].equals("GET_GROUPS") && value.length >= 2) {
            return new GetGroupsRequestDto(value[1].trim());
        }

        if (value[0].equals("REQUEST_ALL_USERS")) {
            return new RequestAllUsersDto();
        }

        return new Request();
    }
}