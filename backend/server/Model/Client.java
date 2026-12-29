package backend.server.Model;

public class Client {
    private int id;
    private String name;
    private String password;

    public Client(String name, String password) {
        this.name = name;
        this.password = password;
    }

    public Client(int id, String name, String password) {
        this.id = id;
        this.name = name;
        this.password = password;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setId(int id) {
        this.id = id;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getPassword() {
        return this.password;
    }

    public String toString() {
        return String.format("%s|%s", this.name, this.password);
    }
}
