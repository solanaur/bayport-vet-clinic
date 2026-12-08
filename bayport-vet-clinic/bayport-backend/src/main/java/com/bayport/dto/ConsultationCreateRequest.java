package com.bayport.dto;

import java.util.ArrayList;
import java.util.List;

public class ConsultationCreateRequest {
    private Long petId;
    private Long appointmentId;
    private String date;
    private String time;
    private String diagnosis;
    private String notes;
    private String vet;
    /** Optional follow-up visit date (yyyy-MM-dd). */
    private String followUpDate;
    /** Days before follow-up to notify: 0, 1, 3, 5, or 7. */
    private Integer followUpAdvanceDays;
    private List<ConsultationServiceRequest> services = new ArrayList<>();

    public Long getPetId() { return petId; }
    public void setPetId(Long petId) { this.petId = petId; }

    public Long getAppointmentId() { return appointmentId; }
    public void setAppointmentId(Long appointmentId) { this.appointmentId = appointmentId; }

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }

    public String getTime() { return time; }
    public void setTime(String time) { this.time = time; }

    public String getDiagnosis() { return diagnosis; }
    public void setDiagnosis(String diagnosis) { this.diagnosis = diagnosis; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public String getVet() { return vet; }
    public void setVet(String vet) { this.vet = vet; }

    public String getFollowUpDate() { return followUpDate; }
    public void setFollowUpDate(String followUpDate) { this.followUpDate = followUpDate; }

    public Integer getFollowUpAdvanceDays() { return followUpAdvanceDays; }
    public void setFollowUpAdvanceDays(Integer followUpAdvanceDays) {
        this.followUpAdvanceDays = followUpAdvanceDays;
    }

    public List<ConsultationServiceRequest> getServices() { return services; }
    public void setServices(List<ConsultationServiceRequest> services) {
        this.services = services != null ? services : new ArrayList<>();
    }
}
