package com.teample.service;

import com.teample.entity.*;
import jakarta.persistence.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@Service
public class OperationsService {
    @PersistenceContext private EntityManager em;
    @Transactional(readOnly = true)
    public List<ServiceAccount> deletions() {
        return em.createQuery("select a from ServiceAccount a where a.status in ('DELETING', 'DELETING_AUTH') order by a.deletionRequestedAt", ServiceAccount.class)
                .setMaxResults(200).getResultList();
    }
    @Transactional(readOnly = true)
    public List<PrivacyFileJob> files() {
        return em.createQuery("select j from PrivacyFileJob j order by j.createdAt", PrivacyFileJob.class).setMaxResults(200).getResultList();
    }
    @Transactional
    public void retryFile(String id, String actor) {
        var job = em.find(PrivacyFileJob.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (job == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        job.setNextAttemptAt(null);
        audit(actor, "FILE_RETRY", id, "QUEUED");
    }
    @Transactional
    public void audit(String actor, String action, String target, String result) { audit(actor, action, target, result, null); }
    @Transactional
    public void audit(String actor, String action, String target, String result, String reason) {
        AdminAudit audit = new AdminAudit();
        audit.setActor(RuntimeLock.hash(actor)); audit.setAction(action); audit.setTarget(RuntimeLock.hash(target)); audit.setResult(result);
        audit.setReason(sanitizeReason(reason));
        em.persist(audit);
    }
    private String sanitizeReason(String reason) {
        if (reason == null) return null;
        String clean = reason.replaceAll("(?i)[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", "[email]")
                .replaceAll("(?<![A-Za-z0-9])\\+?[0-9][0-9 ()-]{7,}[0-9](?![A-Za-z0-9])", "[phone]");
        return clean.substring(0, Math.min(500, clean.length()));
    }
    @Transactional(readOnly = true)
    public List<AdminAudit> audits() {
        return em.createQuery("select a from AdminAudit a order by a.performedAt desc", AdminAudit.class).setMaxResults(200).getResultList();
    }
}
