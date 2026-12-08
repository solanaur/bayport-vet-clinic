package com.bayport.service;

import com.bayport.entity.Owner;
import com.bayport.entity.Pet;
import com.bayport.entity.Reminder;
import com.bayport.entity.ReminderType;
import com.bayport.repository.OwnerRepository;
import com.bayport.repository.PetRepository;
import com.bayport.repository.ReminderRepository;
import com.bayport.util.ClinicTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReminderSchedulerDispatchTest {

    @Mock
    private ReminderRepository reminderRepo;
    @Mock
    private OwnerRepository ownerRepo;
    @Mock
    private PetRepository petRepository;
    @Mock
    private EmailService emailService;
    @Mock
    private SmsService smsService;

    @InjectMocks
    private ReminderScheduler scheduler;

    private Owner owner;
    private Pet pet;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(scheduler, "reminderRepo", reminderRepo);
        ReflectionTestUtils.setField(scheduler, "ownerRepo", ownerRepo);
        ReflectionTestUtils.setField(scheduler, "petRepository", petRepository);
        ReflectionTestUtils.setField(scheduler, "emailService", emailService);
        ReflectionTestUtils.setField(scheduler, "smsService", smsService);

        owner = new Owner();
        owner.setId(2L);
        owner.setFullName("Ada Owner");
        owner.setEmail("ada@example.com");
        owner.setPhone("09171234567");
        owner.setReminderOptOut(false);

        pet = new Pet();
        pet.setId(5L);
        pet.setName("Buddy");
        pet.setOwnerId(2L);
        pet.setRecordStatus("ACTIVE");
    }

    @Test
    void sendDue_skipsFutureDatedReminders() {
        when(emailService.isConfigured()).thenReturn(true);
        when(smsService.isConfigured()).thenReturn(false);
        when(reminderRepo.findBySentFalseAndDateLessThanEqualAndType(ClinicTime.today(), ReminderType.PET))
                .thenReturn(List.of());

        Map<String, Object> result = scheduler.sendDueReminders();

        assertEquals(0, result.get("dueCount"));
        assertEquals(ClinicTime.ZONE_ID, result.get("timezone"));
        verify(emailService, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void sendDue_marksSentOnlyAfterSuccessfulEmail() throws Exception {
        Reminder due = new Reminder();
        due.setId(10L);
        due.setType(ReminderType.PET);
        due.setPetId(5L);
        due.setOwnerId(2L);
        due.setDate(ClinicTime.today());
        due.setMessage("Please bring Buddy in.");
        due.markPending();

        when(emailService.isConfigured()).thenReturn(true);
        when(smsService.isConfigured()).thenReturn(false);
        when(reminderRepo.findBySentFalseAndDateLessThanEqualAndType(ClinicTime.today(), ReminderType.PET))
                .thenReturn(List.of(due));
        when(petRepository.findById(5L)).thenReturn(Optional.of(pet));
        when(ownerRepo.findById(2L)).thenReturn(Optional.of(owner));
        when(reminderRepo.save(any(Reminder.class))).thenAnswer(inv -> inv.getArgument(0));

        Map<String, Object> result = scheduler.sendDueReminders();

        assertEquals(1, result.get("sentCount"));
        assertTrue(due.isSent());
        assertFalseFailed(due);
        verify(emailService).send(eq("ada@example.com"), anyString(), anyString());
    }

    @Test
    void sendDue_marksFailed_whenProviderThrows() throws Exception {
        Reminder due = new Reminder();
        due.setId(11L);
        due.setType(ReminderType.PET);
        due.setPetId(5L);
        due.setOwnerId(2L);
        due.setDate(ClinicTime.today().minusDays(1));
        due.setMessage("Overdue pending reminder");
        due.markPending();

        when(emailService.isConfigured()).thenReturn(true);
        when(smsService.isConfigured()).thenReturn(false);
        when(reminderRepo.findBySentFalseAndDateLessThanEqualAndType(ClinicTime.today(), ReminderType.PET))
                .thenReturn(List.of(due));
        when(petRepository.findById(5L)).thenReturn(Optional.of(pet));
        when(ownerRepo.findById(2L)).thenReturn(Optional.of(owner));
        org.mockito.Mockito.doThrow(new RuntimeException("SMTP 550")).when(emailService)
                .send(anyString(), anyString(), anyString());
        when(reminderRepo.save(any(Reminder.class))).thenAnswer(inv -> inv.getArgument(0));

        Map<String, Object> result = scheduler.sendDueReminders();

        assertEquals(0, result.get("sentCount"));
        assertEquals(1, result.get("failedCount"));
        assertTrue(due.isFailed());
        assertFalse(due.isSent());
    }

    @Test
    void sendDue_alreadySentGuard_doesNotResend() {
        Reminder sent = new Reminder();
        sent.setId(12L);
        sent.setType(ReminderType.PET);
        sent.setPetId(5L);
        sent.setOwnerId(2L);
        sent.setDate(ClinicTime.today());
        sent.markSent();

        when(emailService.isConfigured()).thenReturn(true);
        when(smsService.isConfigured()).thenReturn(false);
        // Query normally excludes sent=true, but guard still covers edge cases.
        when(reminderRepo.findBySentFalseAndDateLessThanEqualAndType(ClinicTime.today(), ReminderType.PET))
                .thenReturn(List.of(sent));

        Map<String, Object> result = scheduler.sendDueReminders();

        assertEquals(1, result.get("skippedCount"));
        verify(emailService, never()).send(anyString(), anyString(), anyString());
    }

    private static void assertFalseFailed(Reminder due) {
        assertFalse(due.isFailed());
    }
}
