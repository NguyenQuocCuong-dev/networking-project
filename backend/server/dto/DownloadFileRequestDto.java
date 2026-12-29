package backend.server.dto;

public class DownloadFileRequestDto extends Request {
    private final int messageId;

    public DownloadFileRequestDto(int messageId) {
        this.messageId = messageId;
    }

    public int getMessageId() {
        return messageId;
    }
}
