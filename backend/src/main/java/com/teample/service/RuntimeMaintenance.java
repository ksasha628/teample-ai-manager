package com.teample.service;
import com.teample.entity.*;
import com.teample.service.transcription.MediaStorageService;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import java.nio.file.*;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
@Service @RequiredArgsConstructor
public class RuntimeMaintenance {
    @PersistenceContext private EntityManager em;
    private final PlatformTransactionManager manager;
    private final ServiceEvents events;
    private final FileDeletionQueue files;
    private final MediaStorageService media;
    @Value("${app.operations.webhook-url:}") private String webhook;
    @Value("${app.support.retention-days:-1}") private int supportRetentionDays;
    @Value("${app.ai.usage-retention-days:-1}") private int aiUsageRetentionDays;
    @Value("${app.ai.stale-running-minutes:30}") private int aiStaleRunningMinutes;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    @Scheduled(fixedDelayString="${app.operations.sweep-ms:60000}",initialDelayString="${app.operations.sweep-ms:60000}")
    public void sweep() {
        var tx=new TransactionTemplate(manager);
        List<String[]> notices=tx.execute(status -> {
            List<String[]> result=new ArrayList<>();
            LocalDateTime staleBefore = AppClock.now().minusMinutes(Math.max(1, aiStaleRunningMinutes));
            List<AiUsage> abandonedAi = em.createQuery("select u from AiUsage u where u.status='RUNNING' and u.createdAt < :before", AiUsage.class)
                    .setParameter("before", staleBefore).setMaxResults(100).getResultList();
            for (AiUsage usage : abandonedAi) {
                usage.setStatus("FAILED");
                usage.setReservedMicros(0);
                usage.setResultId(null);
                result.add(new String[]{"ai-reservation-released:" + usage.getId(), null, "AI_RECOVERY", "An AI request stopped before provider submission; its reserved budget was released."});
            }
            List<AiUsage> unresolvedAi = em.createQuery("select u from AiUsage u where u.status in ('SUBMITTED','UNKNOWN') and u.createdAt < :before", AiUsage.class)
                    .setParameter("before", AppClock.now().minusHours(2)).setMaxResults(100).getResultList();
            for (AiUsage usage : unresolvedAi)
                result.add(new String[]{"ai-reconcile:" + usage.getId(), null, "AI_RECONCILIATION", "An AI provider result remains unresolved; verify provider usage before settling reserved cost."});
            for(var p:em.createQuery("select p from PaymentRecord p where p.status='PENDING' and p.createdAt < :before",PaymentRecord.class)
                    .setParameter("before",AppClock.now().minusHours(1)).getResultList())
                result.add(new String[]{"payment-pending:"+p.getId(),null,"PAYMENT_PENDING","Payment result requires operator reconciliation."});
            for(var p:em.createQuery("select p from PaymentRecord p where p.status in ('DONE','FAILED')",PaymentRecord.class).getResultList())
                result.add(new String[]{"payment:"+p.getId()+":"+p.getStatus(),p.getUserId(),"PAYMENT", "DONE".equals(p.getStatus())?"결제가 완료되었습니다.":"정기결제에 실패했습니다. 결제 수단을 확인해 주세요."});
            for(var s:em.createQuery("select s from Subscription s where s.currentPeriodEnd < :now",Subscription.class).setParameter("now",AppClock.now()).getResultList())
                result.add(new String[]{"expired:"+s.getId()+":"+s.getCurrentPeriodEnd(),s.getUserId(),"EXPIRATION","구독 이용 기간이 만료되었습니다. 구독 상태를 확인해 주세요."});
            for(var a:em.createQuery("select a from ServiceAccount a where a.status in ('DELETING','DELETING_AUTH') and a.deletionRequestedAt < :before",ServiceAccount.class).setParameter("before",AppClock.now().minusHours(24)).getResultList())
                result.add(new String[]{"deletion-delay:"+a.getUserId()+":"+AppClock.today(),null,"DELETION_DELAY","24시간 이상 지연된 회원탈퇴 작업이 있습니다."});
            em.createQuery("delete from RateWindow r where r.windowStart < :before").setParameter("before",System.currentTimeMillis()/60000-60).executeUpdate();
            if (supportRetentionDays >= 0) em.createQuery("delete from SupportTicket t where t.status in ('RESOLVED','REJECTED') and coalesce(t.updatedAt,t.createdAt) < :before")
                    .setParameter("before",AppClock.now().minusDays(supportRetentionDays)).executeUpdate();
            if (aiUsageRetentionDays >= 0) em.createQuery("delete from AiUsage u where u.createdAt < :before")
                    .setParameter("before",AppClock.now().minusDays(aiUsageRetentionDays)).executeUpdate();
            return result;
        });
        if(notices!=null) for(var n:notices) events.emit(n[0],n[1],n[2],n[3]);
        if(webhook.isBlank()) return;
        List<ServiceEvent> pending=tx.execute(status -> em.createQuery("select e from ServiceEvent e where e.userId is null and e.deliveredAt is null and (e.nextAttemptAt is null or e.nextAttemptAt <= :now) order by e.createdAt",ServiceEvent.class)
                .setParameter("now",AppClock.now()).setMaxResults(20).getResultList());
        for(var event:Objects.requireNonNull(pending)) {
            boolean delivered=false;
            try {
                String body=new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(Map.of("text",event.getMessage(),"eventId",event.getId(),"category",event.getCategory()));
                var request=HttpRequest.newBuilder(URI.create(webhook)).timeout(Duration.ofSeconds(10)).header("Content-Type","application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build();
                int code=http.send(request,HttpResponse.BodyHandlers.discarding()).statusCode(); delivered=code>=200&&code<300;
            } catch(InterruptedException e) { Thread.currentThread().interrupt(); return; }
            catch(Exception ignored) { }
            final boolean sent=delivered;
            tx.executeWithoutResult(status -> { var row=em.find(ServiceEvent.class,event.getId(),LockModeType.PESSIMISTIC_WRITE);
                row.setAttempts(row.getAttempts()+1); if(sent) row.setDeliveredAt(AppClock.now());
                else row.setNextAttemptAt(AppClock.now().plusMinutes(Math.min(1440,1L<<Math.min(10,row.getAttempts())))); });
        }
    }
    @Scheduled(fixedDelayString="${app.operations.orphan-sweep-ms:86400000}",initialDelayString="${app.operations.orphan-sweep-ms:86400000}")
    public void orphanFiles() {
        var tx=new TransactionTemplate(manager);
        if(!Files.isDirectory(media.baseDir())) return;
        try(var paths=Files.walk(media.baseDir())) {
            paths.filter(p->Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)).forEach(path -> {
                try {
                    if(Files.getLastModifiedTime(path).toInstant().isAfter(Instant.now().minus(Duration.ofDays(1)))) return;
                    String relative=media.baseDir().relativize(path).toString().replace('\\','/');
                    tx.executeWithoutResult(status -> {
                        long references=em.createQuery("select count(t) from Transcription t where t.storagePath=:path",Long.class).setParameter("path",relative).getSingleResult();
                        if(references==0) files.enqueue(relative);
                    });
                } catch(Exception e) { events.emit("orphan-failure:"+AppClock.today(),null,"STORAGE","고아 파일 점검에 실패했습니다."); }
            });
        } catch(Exception e) { events.emit("storage-scan:"+AppClock.today(),null,"STORAGE","파일 저장소를 점검하지 못했습니다."); }
        tx.executeWithoutResult(status -> {
            for(var r:em.createQuery("select r from StorageReservation r where r.createdAt<:before",StorageReservation.class).setParameter("before",LocalDateTime.now().minusDays(1)).getResultList())
                if(r.getPath()==null || !media.exists(r.getPath())) em.remove(r);
        });
    }
}
