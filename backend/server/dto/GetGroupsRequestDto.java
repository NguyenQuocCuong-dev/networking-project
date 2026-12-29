package backend.server.dto;

public class GetGroupsRequestDto extends Request {
    private final String username;

    public GetGroupsRequestDto(String username) {
        this.username = username;
    }

    public String getUsername() {
        return username;
    }
}
