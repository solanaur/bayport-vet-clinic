package com.bayport.dto;

import com.bayport.entity.BillingRecord;
import com.bayport.entity.Consultation;
import com.bayport.entity.Procedure;
import com.bayport.entity.Reminder;

import java.util.ArrayList;
import java.util.List;

public class ConsultationSaveResponse {
    private Consultation consultation;
    private List<Procedure> procedures = new ArrayList<>();
    private BillingRecord invoice;
    /** Present when a follow-up date was saved and a pending reminder was created/updated. */
    private Reminder followUpReminder;

    public Consultation getConsultation() { return consultation; }
    public void setConsultation(Consultation consultation) { this.consultation = consultation; }

    public List<Procedure> getProcedures() { return procedures; }
    public void setProcedures(List<Procedure> procedures) {
        this.procedures = procedures != null ? procedures : new ArrayList<>();
    }

    public BillingRecord getInvoice() { return invoice; }
    public void setInvoice(BillingRecord invoice) { this.invoice = invoice; }

    public Reminder getFollowUpReminder() { return followUpReminder; }
    public void setFollowUpReminder(Reminder followUpReminder) {
        this.followUpReminder = followUpReminder;
    }
}
