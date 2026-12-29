package backend.server.dto;

public class RequestOnlineDto extends Request {
    private final String username;

    public RequestOnlineDto() {
        this(null);
    }

    public RequestOnlineDto(String username) {
        this.username = username;
    }

    public String getUsername() {
        return username;
    }
}
