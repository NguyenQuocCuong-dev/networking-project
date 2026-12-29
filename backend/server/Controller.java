package backend.server;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import backend.server.Model.Client;
import backend.server.Model.Conversation;
import backend.server.Model.Conversation_member;
import backend.server.Model.Message;
import backend.server.dbHelper.ClientDbHelper;
import backend.server.dbHelper.GroupDbHelper;
import backend.server.dbHelper.MessageDbHelper;
import backend.server.dto.CreateGroupRequestDto;
import backend.server.dto.DownloadFileRequestDto;
import backend.server.dto.GetGroupsRequestDto;
import backend.server.dto.GetMessagesRequestDto;
import backend.server.dto.LoginRequestDto;
import backend.server.dto.RegisterRequestDto;
import backend.server.dto.SendFileRequestDto;
import backend.server.dto.SendMessageRequestDto;

public class Controller {
    private static final Path configPath = Path.of("backend/server/db/config.txt");

    public Client handleLogin(ClientDbHelper clientDB, LoginRequestDto request, BufferedWriter bufferedWriter) {
        Client c = clientDB.getClient(request.getUsername());

        if (c == null) {
            try {
                bufferedWriter.write("Login failed");
                bufferedWriter.newLine();
                bufferedWriter.flush();
            } catch (Exception ex) {
                System.err.println("Error: " + ex.getMessage());
            }
        } else {
            try {
                bufferedWriter.write("Login success");
                bufferedWriter.newLine();
                bufferedWriter.flush();
            } catch (Exception ex) {
                System.err.println("Error: " + ex.getMessage());
            }
        }

        return c;
    }

    public Client handleRegister(ClientDbHelper clientDbHelper, RegisterRequestDto request,
            BufferedWriter bufferedWriter) {

        if (clientDbHelper.getClient(request.getUsername()) != null) {
            try {
                bufferedWriter.write("Account is existed!");
                bufferedWriter.newLine();
                bufferedWriter.flush();
            } catch (Exception e) {
                System.err.println("Error: " + e.getMessage());
            }
        } else {
            try (BufferedReader configReader = Files.newBufferedReader(configPath)) {
                String line = String.format("%s|%s|%s\n",
                        String.format("%d", Integer.parseInt(configReader.readLine()) + 1), request.getUsername(),
                        request.getPassword());

                clientDbHelper.saveClient(line);
                bufferedWriter.write("Register success");
                updateConfig();
                bufferedWriter.newLine();
                bufferedWriter.flush();
            } catch (Exception ex) {
                System.err.println("Error: " + ex.getMessage());
            }
        }

        return clientDbHelper.getClient(request.getUsername());
    }

    private static int parseGroupId(String target) {
        if (target == null || !target.startsWith("GROUP:")) {
            return -1;
        }
        try {
            int id = Integer.parseInt(target.substring("GROUP:".length()).trim());
            return id > 0 ? id : -1;
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    public void handleCreateGroup(ClientDbHelper clientDB, GroupDbHelper groupDB, CreateGroupRequestDto request,
            BufferedWriter bufferedWriter) {
        try {
            String creatorName = request.getCreatorName() != null ? request.getCreatorName().trim() : "";
            String groupName = request.getGroupName() != null ? request.getGroupName().trim() : "";
            if (creatorName.isEmpty() || groupName.isEmpty()) {
                bufferedWriter.write("CREATE_GROUP_FAIL|Tên nhóm hoặc người tạo không hợp lệ");
                bufferedWriter.newLine();
                bufferedWriter.flush();
                return;
            }

            Client creator = clientDB.getClient(creatorName);
            if (creator == null) {
                bufferedWriter.write("CREATE_GROUP_FAIL|Không tìm thấy tài khoản người tạo");
                bufferedWriter.newLine();
                bufferedWriter.flush();
                return;
            }

            Map<String, Client> uniqueMembers = new LinkedHashMap<>();
            uniqueMembers.put(creator.getName(), creator);
            if (request.getMemberNames() != null) {
                for (String memberName : request.getMemberNames()) {
                    if (memberName == null || memberName.isBlank()) {
                        continue;
                    }
                    Client member = clientDB.getClient(memberName.trim());
                    if (member != null) {
                        uniqueMembers.putIfAbsent(member.getName(), member);
                    }
                }
            }

            if (uniqueMembers.size() < 2) {
                bufferedWriter.write("CREATE_GROUP_FAIL|Cần chọn ít nhất 1 thành viên khác");
                bufferedWriter.newLine();
                bufferedWriter.flush();
                return;
            }

            List<Client> memberList = new ArrayList<>(uniqueMembers.values());
            Conversation group = groupDB.createGroup(groupName, memberList);
            bufferedWriter.write(String.format("CREATE_GROUP_OK|%d|%s|%d",
                    group.getId(),
                    Message.escapeContent(group.getName()),
                    memberList.size()));
            bufferedWriter.newLine();
            bufferedWriter.flush();
        } catch (IOException ex) {
            try {
                bufferedWriter.write("CREATE_GROUP_FAIL|" + ex.getMessage());
                bufferedWriter.newLine();
                bufferedWriter.flush();
            } catch (IOException writeEx) {
                System.err.println("Error: " + writeEx.getMessage());
            }
        }
    }

    public void handleGetGroups(GroupDbHelper groupDB, GetGroupsRequestDto request,
            BufferedWriter bufferedWriter) {
        try {
            List<Conversation> groups = groupDB.getGroupsForUser(request.getUsername());
            for (Conversation g : groups) {
                List<Conversation_member> members = groupDB.getMembersOfGroup(g.getId());
                List<String> memberNames = new ArrayList<>(members.size());
                for (Conversation_member m : members) {
                    if (m.getUsername() != null && !m.getUsername().isBlank()) {
                        memberNames.add(m.getUsername());
                    }
                }
                bufferedWriter.write(String.format("%d|%s|%d|%s",
                        g.getId(),
                        Message.escapeContent(g.getName()),
                        memberNames.size(),
                        String.join(",", memberNames)));
                bufferedWriter.newLine();
            }
            bufferedWriter.write("END");
            bufferedWriter.newLine();
            bufferedWriter.flush();
        } catch (IOException ex) {
            System.err.println("Error: " + ex.getMessage());
        }
    }

    public void handleGetAllUsers(ClientDbHelper clientDB, BufferedWriter bufferedWriter) {
        try {
            for (Client c : clientDB.getAllClients()) {
                bufferedWriter.write(c.getId() + "|" + c.getName());
                bufferedWriter.newLine();
            }
            bufferedWriter.write("END");
            bufferedWriter.newLine();
            bufferedWriter.flush();
        } catch (IOException ex) {
            System.err.println("Error: " + ex.getMessage());
        }
    }

    public void handleSendMessage(ClientDbHelper clientDB, MessageDbHelper messageDB, GroupDbHelper groupDB,
            SendMessageRequestDto request, BufferedWriter bufferedWriter) {
        try {
            if (request.getSenderName() == null || request.getSenderName().isBlank()
                    || request.getReceiverName() == null || request.getReceiverName().isBlank()
                    || request.getContent() == null || request.getContent().isBlank()) {
                bufferedWriter.write("SEND_FAIL|Invalid message payload");
                bufferedWriter.newLine();
                bufferedWriter.flush();
                return;
            }

            Client sender = clientDB.getClient(request.getSenderName());
            if (sender == null) {
                bufferedWriter.write("SEND_FAIL|User not found");
                bufferedWriter.newLine();
                bufferedWriter.flush();
                return;
            }

            int groupId = parseGroupId(request.getReceiverName());
            Message saved;
            if (groupId > 0) {
                if (groupDB.getGroupById(groupId) == null || !groupDB.isMember(groupId, sender.getName())) {
                    bufferedWriter.write("SEND_FAIL|Bạn không thuộc nhóm này");
                    bufferedWriter.newLine();
                    bufferedWriter.flush();
                    return;
                }
                saved = messageDB.saveGroupMessage(sender, groupId, request.getContent());
            } else {
                Client receiver = clientDB.getClient(request.getReceiverName());
                if (receiver == null) {
                    bufferedWriter.write("SEND_FAIL|User not found");
                    bufferedWriter.newLine();
                    bufferedWriter.flush();
                    return;
                }
                saved = messageDB.saveMessage(sender, receiver, request.getContent());
            }

            bufferedWriter.write(String.format("SEND_OK|%d|%s", saved.getId(), saved.getTimestamp()));
            bufferedWriter.newLine();
            bufferedWriter.flush();
        } catch (IOException ex) {
            try {
                bufferedWriter.write("SEND_FAIL|" + ex.getMessage());
                bufferedWriter.newLine();
                bufferedWriter.flush();
            } catch (IOException writeEx) {
                System.err.println("Error: " + writeEx.getMessage());
            }
        }
    }

    public void handleGetMessages(MessageDbHelper messageDB, GroupDbHelper groupDB, GetMessagesRequestDto request,
            BufferedWriter bufferedWriter) {
        try {
            int groupId = parseGroupId(request.getUser2Name());
            if (groupId > 0 && !groupDB.isMember(groupId, request.getUser1Name())) {
                bufferedWriter.write("END");
                bufferedWriter.newLine();
                bufferedWriter.flush();
                return;
            }

            List<Message> messages = messageDB.getMessagesBetween(
                    request.getUser1Name(),
                    request.getUser2Name(),
                    request.getAfterMessageId());
            for (Message m : messages) {
                bufferedWriter.write(String.format("%d|%s|%s|%s|%s|%s|%s",
                        m.getId(),
                        m.getSenderName(),
                        m.getReceiverName(),
                        m.getTimestamp(),
                        m.getType(),
                        m.getFilePath(),
                        Message.escapeContent(m.getContent())));
                bufferedWriter.newLine();
            }
            bufferedWriter.write("END");
            bufferedWriter.newLine();
            bufferedWriter.flush();
        } catch (IOException ex) {
            System.err.println("Error: " + ex.getMessage());
        }
    }

    public void handleSendFile(ClientDbHelper clientDB, MessageDbHelper messageDB, GroupDbHelper groupDB,
            SendFileRequestDto request, BufferedWriter bufferedWriter) {
        try {
            if (request.getSenderName() == null || request.getSenderName().isBlank()
                    || request.getReceiverName() == null || request.getReceiverName().isBlank()
                    || request.getFileName() == null || request.getFileName().isBlank()
                    || request.getBase64Data() == null || request.getBase64Data().isBlank()) {
                bufferedWriter.write("SEND_FAIL|Invalid file payload");
                bufferedWriter.newLine();
                bufferedWriter.flush();
                return;
            }

            Client sender = clientDB.getClient(request.getSenderName());
            if (sender == null) {
                bufferedWriter.write("SEND_FAIL|User not found");
                bufferedWriter.newLine();
                bufferedWriter.flush();
                return;
            }

            int groupId = parseGroupId(request.getReceiverName());
            Client receiver = null;
            if (groupId > 0) {
                if (groupDB.getGroupById(groupId) == null || !groupDB.isMember(groupId, sender.getName())) {
                    bufferedWriter.write("SEND_FAIL|Bạn không thuộc nhóm này");
                    bufferedWriter.newLine();
                    bufferedWriter.flush();
                    return;
                }
            } else {
                receiver = clientDB.getClient(request.getReceiverName());
                if (receiver == null) {
                    bufferedWriter.write("SEND_FAIL|User not found");
                    bufferedWriter.newLine();
                    bufferedWriter.flush();
                    return;
                }
            }

            byte[] bytes;
            try {
                bytes = Base64.getDecoder().decode(request.getBase64Data());
            } catch (IllegalArgumentException ex) {
                bufferedWriter.write("SEND_FAIL|Invalid file data");
                bufferedWriter.newLine();
                bufferedWriter.flush();
                return;
            }

            if (bytes.length == 0 || bytes.length > MessageDbHelper.MAX_FILE_BYTES) {
                bufferedWriter.write("SEND_FAIL|File size invalid (max 10 MB)");
                bufferedWriter.newLine();
                bufferedWriter.flush();
                return;
            }

            Message saved = groupId > 0
                    ? messageDB.saveGroupFileMessage(sender, groupId, request.getFileName(), bytes)
                    : messageDB.saveFileMessage(sender, receiver, request.getFileName(), bytes);
            bufferedWriter.write(String.format("SEND_FILE_OK|%d|%s|%s|%s",
                    saved.getId(),
                    saved.getTimestamp(),
                    saved.getContent(),
                    saved.getFilePath()));
            bufferedWriter.newLine();
            bufferedWriter.flush();
        } catch (IOException ex) {
            try {
                bufferedWriter.write("SEND_FAIL|" + ex.getMessage());
                bufferedWriter.newLine();
                bufferedWriter.flush();
            } catch (IOException writeEx) {
                System.err.println("Error: " + writeEx.getMessage());
            }
        }
    }

    public void handleDownloadFile(MessageDbHelper messageDB, DownloadFileRequestDto request,
            BufferedWriter bufferedWriter) {
        try {
            Message msg = messageDB.getMessageById(request.getMessageId());
            if (msg == null || !"FILE".equals(msg.getType())) {
                bufferedWriter.write("FILE_FAIL|File not found");
                bufferedWriter.newLine();
                bufferedWriter.flush();
                return;
            }

            byte[] bytes = messageDB.readStoredFile(msg);
            String base64 = Base64.getEncoder().encodeToString(bytes);
            bufferedWriter.write("FILE_DATA|" + msg.getContent() + "|" + base64);
            bufferedWriter.newLine();
            bufferedWriter.flush();
        } catch (IOException | SecurityException ex) {
            try {
                bufferedWriter.write("FILE_FAIL|" + ex.getMessage());
                bufferedWriter.newLine();
                bufferedWriter.flush();
            } catch (IOException writeEx) {
                System.err.println("Error: " + writeEx.getMessage());
            }
        }
    }

    private static void updateConfig() throws IOException {
        String value;
        try (BufferedReader reader = Files.newBufferedReader(configPath)) {
            value = reader.readLine();
        }
        int next = Integer.parseInt(value.trim()) + 1;
        try (BufferedWriter writer = Files.newBufferedWriter(configPath)) {
            writer.write(String.valueOf(next));
        }
    }

}