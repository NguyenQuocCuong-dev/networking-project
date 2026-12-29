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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import backend.server.Model.Client;
import backend.server.Model.Conversation;
import backend.server.Model.Conversation_member;
import backend.server.Model.Message;

public class GroupDbHelper {
    private static final Path conversationsPath = Paths.get("backend/server/db/conversations.txt");
    private static final Path membersPath = Paths.get("backend/server/db/conversation_members.txt");

    private int lastGroupId;

    private GroupDbHelper() {
        this.lastGroupId = loadLastGroupId();
    }

    private static class Holder {
        private static final GroupDbHelper INSTANCE = new GroupDbHelper();
    }

    public static GroupDbHelper getInstance() {
        return Holder.INSTANCE;
    }

    private int loadLastGroupId() {
        if (!Files.exists(conversationsPath)) {
            return 0;
        }
        int maxId = 0;
        try (BufferedReader reader = Files.newBufferedReader(conversationsPath, StandardCharsets.UTF_8)) {
            String rawLine;
            while ((rawLine = reader.readLine()) != null) {
                if (rawLine.isBlank()) {
                    continue;
                }
                String[] parts = rawLine.split("\\|", 3);
                if (parts.length < 3) {
                    continue;
                }
                try {
                    int id = Integer.parseInt(parts[0].trim());
                    if (id > maxId) {
                        maxId = id;
                    }
                } catch (NumberFormatException ignored) {
                    // skip malformed line
                }
            }
        } catch (IOException ex) {
            System.err.println("Error loading lastGroupId: " + ex.getMessage());
        }
        return maxId;
    }

    public synchronized Conversation createGroup(String groupName, List<Client> members) throws IOException {
        Path convParent = conversationsPath.getParent();
        if (convParent != null) {
            Files.createDirectories(convParent);
        }
        Path memParent = membersPath.getParent();
        if (memParent != null) {
            Files.createDirectories(memParent);
        }

        int id = ++lastGroupId;
        String safeName = Message.escapeContent(groupName.trim());

        try (BufferedWriter convWriter = Files.newBufferedWriter(
                conversationsPath,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND)) {
            convWriter.write(id + "|GROUP|" + safeName);
            convWriter.newLine();
        }

        Map<String, Client> uniqueMembers = new LinkedHashMap<>();
        for (Client member : members) {
            if (member != null && member.getName() != null && !member.getName().isBlank()) {
                uniqueMembers.putIfAbsent(member.getName(), member);
            }
        }

        try (BufferedWriter memWriter = Files.newBufferedWriter(
                membersPath,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND)) {
            for (Client member : uniqueMembers.values()) {
                memWriter.write(id + "|" + member.getId() + "|" + member.getName());
                memWriter.newLine();
            }
        }

        return new Conversation(id, "GROUP", groupName.trim());
    }

    public synchronized List<Conversation> getGroupsForUser(String username) {
        List<Conversation> result = new ArrayList<>();
        if (username == null || username.isBlank() || !Files.exists(membersPath) || !Files.exists(conversationsPath)) {
            return result;
        }

        Set<Integer> groupIds = new HashSet<>();
        try (BufferedReader reader = Files.newBufferedReader(membersPath, StandardCharsets.UTF_8)) {
            String rawLine;
            while ((rawLine = reader.readLine()) != null) {
                if (rawLine.isBlank()) {
                    continue;
                }
                String[] parts = rawLine.split("\\|", 3);
                if (parts.length < 3) {
                    continue;
                }
                if (parts[2].equals(username)) {
                    try {
                        groupIds.add(Integer.parseInt(parts[0].trim()));
                    } catch (NumberFormatException ignored) {
                        // skip malformed line
                    }
                }
            }
        } catch (IOException ex) {
            System.err.println("Error reading conversation members: " + ex.getMessage());
            return result;
        }

        if (groupIds.isEmpty()) {
            return result;
        }

        try (BufferedReader reader = Files.newBufferedReader(conversationsPath, StandardCharsets.UTF_8)) {
            String rawLine;
            while ((rawLine = reader.readLine()) != null) {
                if (rawLine.isBlank()) {
                    continue;
                }
                String[] parts = rawLine.split("\\|", 3);
                if (parts.length < 3) {
                    continue;
                }
                try {
                    int id = Integer.parseInt(parts[0].trim());
                    if (groupIds.contains(id)) {
                        result.add(new Conversation(id, parts[1], Message.unescapeContent(parts[2])));
                    }
                } catch (NumberFormatException ignored) {
                    // skip malformed line
                }
            }
        } catch (IOException ex) {
            System.err.println("Error reading conversations: " + ex.getMessage());
        }

        return result;
    }

    public synchronized Conversation getGroupById(int groupId) {
        if (groupId <= 0 || !Files.exists(conversationsPath)) {
            return null;
        }
        try (BufferedReader reader = Files.newBufferedReader(conversationsPath, StandardCharsets.UTF_8)) {
            String rawLine;
            while ((rawLine = reader.readLine()) != null) {
                if (rawLine.isBlank()) {
                    continue;
                }
                String[] parts = rawLine.split("\\|", 3);
                if (parts.length < 3) {
                    continue;
                }
                try {
                    int id = Integer.parseInt(parts[0].trim());
                    if (id == groupId) {
                        return new Conversation(id, parts[1], Message.unescapeContent(parts[2]));
                    }
                } catch (NumberFormatException ignored) {
                    // skip malformed line
                }
            }
        } catch (IOException ex) {
            System.err.println("Error reading conversation by id: " + ex.getMessage());
        }
        return null;
    }

    public synchronized List<Conversation_member> getMembersOfGroup(int groupId) {
        List<Conversation_member> result = new ArrayList<>();
        if (groupId <= 0 || !Files.exists(membersPath)) {
            return result;
        }
        try (BufferedReader reader = Files.newBufferedReader(membersPath, StandardCharsets.UTF_8)) {
            String rawLine;
            while ((rawLine = reader.readLine()) != null) {
                if (rawLine.isBlank()) {
                    continue;
                }
                String[] parts = rawLine.split("\\|", 3);
                if (parts.length < 3) {
                    continue;
                }
                try {
                    int convId = Integer.parseInt(parts[0].trim());
                    int userId = Integer.parseInt(parts[1].trim());
                    if (convId == groupId) {
                        result.add(new Conversation_member(userId, convId, parts[2]));
                    }
                } catch (NumberFormatException ignored) {
                    // skip malformed line
                }
            }
        } catch (IOException ex) {
            System.err.println("Error reading group members: " + ex.getMessage());
        }
        return result;
    }

    public synchronized boolean isMember(int groupId, String username) {
        if (groupId <= 0 || username == null || username.isBlank() || !Files.exists(membersPath)) {
            return false;
        }
        try (BufferedReader reader = Files.newBufferedReader(membersPath, StandardCharsets.UTF_8)) {
            String rawLine;
            while ((rawLine = reader.readLine()) != null) {
                if (rawLine.isBlank()) {
                    continue;
                }
                String[] parts = rawLine.split("\\|", 3);
                if (parts.length < 3) {
                    continue;
                }
                try {
                    int convId = Integer.parseInt(parts[0].trim());
                    if (convId == groupId && parts[2].equals(username)) {
                        return true;
                    }
                } catch (NumberFormatException ignored) {
                    // skip malformed line
                }
            }
        } catch (IOException ex) {
            System.err.println("Error checking group membership: " + ex.getMessage());
        }
        return false;
    }
}
