package backend.server.Model;

public class Message {
    private final int id;
    private final int client1Id;
    private final int client2Id;
    private final String senderName;
    private final String receiverName;
    private final String content;
    private final String timestamp;
    private final String type;
    private final String filePath;

    public Message(int id, int client1Id, int client2Id, String senderName, String receiverName, String content,
            String timestamp) {
        this(id, client1Id, client2Id, senderName, receiverName, content, timestamp, "TEXT", "");
    }

    public Message(int id, int client1Id, int client2Id, String senderName, String receiverName, String content,
            String timestamp, String type, String filePath) {
        this.id = id;
        this.client1Id = client1Id;
        this.client2Id = client2Id;
        this.senderName = senderName;
        this.receiverName = receiverName;
        this.content = content;
        this.timestamp = timestamp;
        this.type = type != null ? type : "TEXT";
        this.filePath = filePath != null ? filePath : "";
    }

    public int getId() {
        return id;
    }

    public int getClient1Id() {
        return client1Id;
    }

    public int getClient2Id() {
        return client2Id;
    }

    public String getSenderName() {
        return senderName;
    }

    public String getReceiverName() {
        return receiverName;
    }

    public String getContent() {
        return content;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public String getType() {
        return type;
    }

    public String getFilePath() {
        return filePath;
    }

    public static String escapeContent(String raw) {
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

    public static String unescapeContent(String escaped) {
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
}
