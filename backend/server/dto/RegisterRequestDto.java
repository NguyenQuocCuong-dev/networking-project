package backend.server.dto;

public class RegisterRequestDto extends Request {
    private String username;
    private String password;
    private String requestType; // LOGIN, REGISTER

    public RegisterRequestDto(String requestType, String username, String password) {
        super();
        this.requestType = requestType;
        this.username = username;
        this.password = password;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getRequestType() {
        return requestType;
    }

    public void setRequestType(String requestType) {
        this.requestType = requestType;
    }
}
