package backend.server.dto;

import backend.server.Model.Client;

public class ResponseOnlineClient {
    private final Client client;

    public ResponseOnlineClient(Client client) {
        this.client = client;
    }

    public String toResponse() {
        return String.format("%s|%s", client.getId(), client.getName());
    }
}
