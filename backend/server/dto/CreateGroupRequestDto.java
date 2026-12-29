package backend.server.dto;

import java.util.List;

public class CreateGroupRequestDto extends Request {
    private final String creatorName;
    private final String groupName;
    private final List<String> memberNames;

    public CreateGroupRequestDto(String creatorName, String groupName, List<String> memberNames) {
        this.creatorName = creatorName;
        this.groupName = groupName;
        this.memberNames = memberNames;
    }

    public String getCreatorName() {
        return creatorName;
    }

    public String getGroupName() {
        return groupName;
    }

    public List<String> getMemberNames() {
        return memberNames;
    }
}
