package backend.server.dbHelper;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import backend.server.Model.Client;

public class ClientDbHelper {
    private static final Path path = Paths.get("backend/server/db/client.txt");

    private ClientDbHelper() {
    }

    private static class Holder {
        private static final ClientDbHelper INSTANCE = new ClientDbHelper();
    }

    public static ClientDbHelper getInstance() {
        return Holder.INSTANCE;
    }

    public Client getClient(String name) {
        try (BufferedReader bufferedReader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String rawLine = null;
            while ((rawLine = bufferedReader.readLine()) != null) {
                if (rawLine.isBlank()) {
                    continue;
                }
                String[] line = rawLine.split("\\|");
                if (line.length < 3) {
                    continue;
                }
                if (line[1].equals(name)) {
                    return new Client(Integer.parseInt(line[0]), line[1], line[2]);
                }
            }
        } catch (Exception ex) {
            System.out.println("Error: " + ex.getMessage());
        }

        return null;
    }

    public synchronized boolean saveClient(String data) {
        try (BufferedWriter bufferedWriter = Files.newBufferedWriter(
                path,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND)) {
            bufferedWriter.write(data);
            bufferedWriter.newLine();
            return true;
        } catch (IOException ex) {
            System.out.println("Error: " + ex.getMessage());
        }
        return false;
    }

    public List<Client> getAllClients() {
        Map<String, Client> uniqueClients = new LinkedHashMap<>();
        try (BufferedReader bufferedReader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String rawLine;
            while ((rawLine = bufferedReader.readLine()) != null) {
                if (rawLine.isBlank()) {
                    continue;
                }
                String[] line = rawLine.split("\\|");
                if (line.length < 3) {
                    continue;
                }
                try {
                    int id = Integer.parseInt(line[0].trim());
                    String name = line[1].trim();
                    String password = line[2];
                    if (!name.isEmpty()) {
                        uniqueClients.putIfAbsent(name, new Client(id, name, password));
                    }
                } catch (NumberFormatException ignored) {
                    // skip malformed line
                }
            }
        } catch (IOException ex) {
            System.out.println("Error: " + ex.getMessage());
        }
        return new ArrayList<>(uniqueClients.values());
    }
}
