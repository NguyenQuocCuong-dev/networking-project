package backend.server.dto;

public class Request {
    private int clientId;

    public Request() {
    }

    public Request(int clientId) {
        this.clientId = clientId;
    }

    public int getClientId() {
        return clientId;
    }
}
