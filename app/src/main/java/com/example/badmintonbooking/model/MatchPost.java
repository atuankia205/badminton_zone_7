package com.example.badmintonbooking.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

@Entity(tableName = "match_posts")
public class MatchPost implements Serializable {

    @PrimaryKey
    @NonNull
    private String postId;
    private String authorName;
    private String courtName;
    private String date;
    private String timeSlot;
    private String levelRequired;
    private String pricePerPerson;
    private int maxPlayers;
    private int currentPlayers;
    private boolean isJoined;

    // Các trường đồng bộ Firebase (không làm thay đổi schema Room version 1)
    @Ignore
    private String authorId;
    @Ignore
    private String authorEmail;
    @Ignore
    private double authorReputation = 5.0;
    @Ignore
    private String approvalStatus = "APPROVED";
    @Ignore
    private Map<String, String> participants = new HashMap<>();

    public MatchPost(@NonNull String postId, String authorName, String courtName, String date, String timeSlot, String levelRequired, String pricePerPerson, int maxPlayers, int currentPlayers, boolean isJoined) {
        this.postId = postId;
        this.authorName = authorName;
        this.courtName = courtName;
        this.date = date;
        this.timeSlot = timeSlot;
        this.levelRequired = levelRequired;
        this.pricePerPerson = pricePerPerson;
        this.maxPlayers = maxPlayers;
        this.currentPlayers = currentPlayers;
        this.isJoined = isJoined;
    }

    @NonNull
    public String getPostId() { return postId; }
    public void setPostId(@NonNull String postId) { this.postId = postId; }
    public String getAuthorName() { return authorName; }
    public String getCourtName() { return courtName; }
    public String getDate() { return date; }
    public String getTimeSlot() { return timeSlot; }
    public String getLevelRequired() { return levelRequired; }
    public String getPricePerPerson() { return pricePerPerson; }
    public int getMaxPlayers() { return maxPlayers; }
    public int getCurrentPlayers() { return currentPlayers; }
    public void setCurrentPlayers(int currentPlayers) { this.currentPlayers = currentPlayers; }
    public boolean isJoined() { return isJoined; }
    public void setJoined(boolean joined) { isJoined = joined; }

    public String getAuthorId() { return authorId; }
    public void setAuthorId(String authorId) { this.authorId = authorId; }

    public String getAuthorEmail() { return authorEmail; }
    public void setAuthorEmail(String authorEmail) { this.authorEmail = authorEmail; }

    public double getAuthorReputation() { return authorReputation; }
    public void setAuthorReputation(double authorReputation) { this.authorReputation = authorReputation; }

    public String getApprovalStatus() { return approvalStatus; }
    public void setApprovalStatus(String approvalStatus) { this.approvalStatus = approvalStatus; }

    public Map<String, String> getParticipants() { return participants; }
    public void setParticipants(Map<String, String> participants) {
        this.participants = participants != null ? participants : new HashMap<>();
    }

    public boolean hasParticipant(String uid) {
        return uid != null && participants != null && participants.containsKey(uid);
    }
}
