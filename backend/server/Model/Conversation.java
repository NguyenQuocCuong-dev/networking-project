package backend.server.Model;

public class Conversation {
    private int id;
    private String type; // single chat or group chat
    private String name;

    public Conversation(int id, String type) {
        this(id, type, "");
    }

    public Conversation(int id, String type, String name) {
        this.id = id;
        this.type = type;
        this.name = name != null ? name : "";
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name != null ? name : "";
    }
}
