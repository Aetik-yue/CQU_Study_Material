package com.netchat.server;

import com.netchat.protocol.Payloads;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 服务端维护的通信群组对象（非全员广播，仅限群成员路由）。
 */
public final class ChatGroup {
    private final String groupId;
    private final String groupName;
    private final String creator;
    private final long createdAtMs;
    private final Set<String> members = Collections.synchronizedSet(new LinkedHashSet<>());

    public ChatGroup(String groupId, String groupName, String creator, Collection<String> initialMembers) {
        this.groupId = groupId;
        this.groupName = groupName;
        this.creator = creator;
        this.createdAtMs = System.currentTimeMillis();
        this.members.add(creator);
        this.members.addAll(initialMembers);
    }

    public String getGroupId() {
        return groupId;
    }

    public String getGroupName() {
        return groupName;
    }

    public String getCreator() {
        return creator;
    }

    public long getCreatedAtMs() {
        return createdAtMs;
    }

    public boolean hasMember(String username) {
        return members.contains(username);
    }

    public List<String> getMembersSnapshot() {
        synchronized (members) {
            return new ArrayList<>(members);
        }
    }

    public boolean removeMember(String username) {
        return members.remove(username);
    }

    public Payloads.GroupInfo toGroupInfo() {
        return new Payloads.GroupInfo(groupId, groupName, creator, getMembersSnapshot(), createdAtMs);
    }
}
