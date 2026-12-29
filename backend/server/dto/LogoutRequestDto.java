package backend.server.dto;

public class LogoutRequestDto extends Request {
    private final String username;

    public LogoutRequestDto(String username) {
        this.username = username;
    }

    public String getUsername() {
        return username;
    }
}
