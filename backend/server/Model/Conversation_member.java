package backend.server.Model;

public class Conversation_member {
    private int userId;
    private int conversationId;
    private String username;

    public Conversation_member(int userId, int conversationId) {
        this(userId, conversationId, "");
    }

    public Conversation_member(int userId, int conversationId, String username) {
        this.userId = userId;
        this.conversationId = conversationId;
        this.username = username != null ? username : "";
    }

    public int getUserId() {
        return userId;
    }

    public void setUserId(int userId) {
        this.userId = userId;
    }

    public int getConversationId() {
        return conversationId;
    }

    public void setConversationId(int conversationId) {
        this.conversationId = conversationId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username != null ? username : "";
    }
}
