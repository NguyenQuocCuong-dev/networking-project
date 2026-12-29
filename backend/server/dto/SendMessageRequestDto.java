package backend.server.dto;

public class SendMessageRequestDto extends Request {
    private final String senderName;
    private final String receiverName;
    private final String content;

    public SendMessageRequestDto(String senderName, String receiverName, String content) {
        this.senderName = senderName;
        this.receiverName = receiverName;
        this.content = content;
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
}
