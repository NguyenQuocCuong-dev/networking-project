package backend.server.dbHelper;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import backend.server.Model.Client;
import backend.server.Model.Message;

public class MessageDbHelper {
    private static final Path path = Paths.get("backend/server/db/messages.txt");
    private static final Path filesDir = Paths.get("backend/server/db/files");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    public static final int MAX_FILE_BYTES = 10 * 1024 * 1024;

    private int lastId;

    private MessageDbHelper() {
        this.lastId = loadLastId();
    }

    private static class Holder {
        private static final MessageDbHelper INSTANCE = new MessageDbHelper();
    }

    public static MessageDbHelper getInstance() {
        return Holder.INSTANCE;
    }

    private int loadLastId() {
        if (!Files.exists(path)) {
            return 0;
        }
        int maxId = 0;
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String rawLine;
            while ((rawLine = reader.readLine()) != null) {
                if (rawLine.isBlank()) {
                    continue;
                }
                String[] parts = rawLine.split("\\|", 7);
                if (parts.length < 7) {
                    continue;
                }
                try {
                    int id = Integer.parseInt(parts[0].trim());
                    if (id > maxId) {
                        maxId = id;
                    }
                } catch (NumberFormatException ignored) {
                    // skip malformed line
                }
            }
        } catch (IOException ex) {
            System.err.println("Error loading messages lastId: " + ex.getMessage());
        }
        return maxId;
    }

    private static String sanitizeFileName(String original) {
        if (original == null || original.isBlank()) {
            return "file";
        }
        String name = original;
        int lastSlash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (lastSlash >= 0) {
            name = name.substring(lastSlash + 1);
        }
        name = name.replace("..", "_");
        StringBuilder sb = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char ch = name.charAt(i);
            if (ch < 32 || ch == '|' || ch == '/' || ch == '\\' || ch == ':' || ch == '*'
                    || ch == '?' || ch == '"' || ch == '<' || ch == '>') {
                sb.append('_');
            } else {
                sb.append(ch);
            }
        }
        String cleaned = sb.toString().trim();
        if (cleaned.length() > 120) {
            cleaned = cleaned.substring(0, 120);
        }
        return cleaned.isBlank() ? "file" : cleaned;
    }

    private static Message parseLine(String rawLine) {
        if (rawLine == null || rawLine.isBlank()) {
            return null;
        }
        String[] parts = rawLine.split("\\|", 7);
        if (parts.length < 7) {
            return null;
        }

        int id;
        int senderId;
        int receiverId;
        try {
            id = Integer.parseInt(parts[0].trim());
            senderId = Integer.parseInt(parts[1].trim());
            receiverId = Integer.parseInt(parts[2].trim());
        } catch (NumberFormatException ignored) {
            return null;
        }

        String senderName = parts[3];
        String receiverName = parts[4];
        String timestamp = parts[5];
        String payload = parts[6];

        if (payload.startsWith("FILE|")) {
            String[] fileParts = payload.split("\\|", 3);
            if (fileParts.length == 3) {
                return new Message(id, senderId, receiverId, senderName, receiverName,
                        fileParts[1], timestamp, "FILE", fileParts[2]);
            }
            return null;
        }

        return new Message(id, senderId, receiverId, senderName, receiverName,
                Message.unescapeContent(payload), timestamp, "TEXT", "");
    }

    public synchronized Message saveMessage(Client sender, Client receiver, String content) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        int id = ++lastId;
        String timestamp = LocalDateTime.now().format(TIME_FORMATTER);
        String escapedContent = Message.escapeContent(content);
        String line = String.format("%d|%d|%d|%s|%s|%s|%s",
                id,
                sender.getId(),
                receiver.getId(),
                sender.getName(),
                receiver.getName(),
                timestamp,
                escapedContent);

        try (BufferedWriter writer = Files.newBufferedWriter(
                path,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND)) {
            writer.write(line);
            writer.newLine();
        }

        return new Message(id, sender.getId(), receiver.getId(), sender.getName(), receiver.getName(), content,
                timestamp, "TEXT", "");
    }

    public synchronized Message saveFileMessage(Client sender, Client receiver, String originalFileName,
            byte[] fileBytes) throws IOException {
        if (fileBytes == null || fileBytes.length == 0) {
            throw new IOException("File rỗng");
        }
        if (fileBytes.length > MAX_FILE_BYTES) {
            throw new IOException("File vượt quá giới hạn 10 MB");
        }

        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.createDirectories(filesDir);

        int id = ++lastId;
        String safeName = sanitizeFileName(originalFileName);
        String storedFileName = id + "_" + safeName;
        Path savedFile = filesDir.resolve(storedFileName);
        Files.write(savedFile, fileBytes);

        String storedPath = "backend/server/db/files/" + storedFileName;
        String timestamp = LocalDateTime.now().format(TIME_FORMATTER);
        String line = String.format("%d|%d|%d|%s|%s|%s|FILE|%s|%s",
                id,
                sender.getId(),
                receiver.getId(),
                sender.getName(),
                receiver.getName(),
                timestamp,
                safeName,
                storedPath);

        try (BufferedWriter writer = Files.newBufferedWriter(
                path,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND)) {
            writer.write(line);
            writer.newLine();
        }

        return new Message(id, sender.getId(), receiver.getId(), sender.getName(), receiver.getName(), safeName,
                timestamp, "FILE", storedPath);
    }

    public synchronized Message saveGroupMessage(Client sender, int groupId, String content) throws IOException {
        return saveMessage(sender, new Client(groupId, "GROUP:" + groupId, ""), content);
    }

    public synchronized Message saveGroupFileMessage(Client sender, int groupId, String originalFileName,
            byte[] fileBytes) throws IOException {
        return saveFileMessage(sender, new Client(groupId, "GROUP:" + groupId, ""), originalFileName, fileBytes);
    }

    public synchronized List<Message> getMessagesBetween(String user1, String user2, int afterMessageId) {
        List<Message> result = new ArrayList<>();
        if (!Files.exists(path) || user1 == null || user1.isBlank() || user2 == null || user2.isBlank()) {
            return result;
        }

        boolean isGroup = user2.startsWith("GROUP:");

        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String rawLine;
            while ((rawLine = reader.readLine()) != null) {
                Message msg = parseLine(rawLine);
                if (msg == null || msg.getId() <= afterMessageId) {
                    continue;
                }
                boolean match;
                if (isGroup) {
                    match = msg.getReceiverName().equals(user2);
                } else {
                    match = (msg.getSenderName().equals(user1) && msg.getReceiverName().equals(user2))
                            || (msg.getSenderName().equals(user2) && msg.getReceiverName().equals(user1));
                }
                if (match) {
                    result.add(msg);
                }
            }
        } catch (IOException ex) {
            System.err.println("Error reading messages: " + ex.getMessage());
        }

        return result;
    }

    public synchronized Message getMessageById(int messageId) {
        if (!Files.exists(path) || messageId <= 0) {
            return null;
        }
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String rawLine;
            while ((rawLine = reader.readLine()) != null) {
                Message msg = parseLine(rawLine);
                if (msg != null && msg.getId() == messageId) {
                    return msg;
                }
            }
        } catch (IOException ex) {
            System.err.println("Error reading message by id: " + ex.getMessage());
        }
        return null;
    }

    public byte[] readStoredFile(Message message) throws IOException {
        if (message == null || !"FILE".equals(message.getType())
                || message.getFilePath() == null || message.getFilePath().isBlank()) {
            throw new IOException("Tin nhắn không chứa file hợp lệ");
        }
        Path baseDir = filesDir.toAbsolutePath().normalize();
        Path target = Paths.get(message.getFilePath()).toAbsolutePath().normalize();
        if (!target.startsWith(baseDir)) {
            throw new SecurityException("Đường dẫn file không hợp lệ");
        }
        if (!Files.isRegularFile(target)) {
            throw new IOException("File không tồn tại trên server");
        }
        return Files.readAllBytes(target);
    }
}
