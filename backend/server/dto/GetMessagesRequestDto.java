package backend.server.dto;

public class GetMessagesRequestDto extends Request {
    private final String user1Name;
    private final String user2Name;
    private final int afterMessageId;

    public GetMessagesRequestDto(String user1Name, String user2Name, int afterMessageId) {
        this.user1Name = user1Name;
        this.user2Name = user2Name;
        this.afterMessageId = afterMessageId;
    }

    public String getUser1Name() {
        return user1Name;
    }

    public String getUser2Name() {
        return user2Name;
    }

    public int getAfterMessageId() {
        return afterMessageId;
    }
}
