package com.bayport.dto;

/**
 * Optional follow-up appointment fields for an existing consultation.
 */
public class ConsultationFollowUpRequest {
    /** Follow-up visit date (yyyy-MM-dd), or blank/null to clear. */
    private String followUpDate;
    /** Days before follow-up to notify: 0, 1, 3, 5, or 7. */
    private Integer followUpAdvanceDays;

    public String getFollowUpDate() {
        return followUpDate;
    }

    public void setFollowUpDate(String followUpDate) {
        this.followUpDate = followUpDate;
    }

    public Integer getFollowUpAdvanceDays() {
        return followUpAdvanceDays;
    }

    public void setFollowUpAdvanceDays(Integer followUpAdvanceDays) {
        this.followUpAdvanceDays = followUpAdvanceDays;
    }
}
