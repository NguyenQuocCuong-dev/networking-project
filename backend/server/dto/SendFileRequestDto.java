package backend.server.dto;

public class SendFileRequestDto extends Request {
    private final String senderName;
    private final String receiverName;
    private final String fileName;
    private final String base64Data;

    public SendFileRequestDto(String senderName, String receiverName, String fileName, String base64Data) {
        this.senderName = senderName;
        this.receiverName = receiverName;
        this.fileName = fileName;
        this.base64Data = base64Data;
    }

    public String getSenderName() {
        return senderName;
    }

    public String getReceiverName() {
        return receiverName;
    }

    public String getFileName() {
        return fileName;
    }

    public String getBase64Data() {
        return base64Data;
    }
}
