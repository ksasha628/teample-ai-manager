package com.teample.service;

import com.teample.entity.PrivacyFileJob;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FileDeletionQueue {
    @PersistenceContext private EntityManager em;

    /** Enqueue in the same transaction that removes the last database reference. */
    @Transactional
    public void enqueue(String path) {
        enqueue(path, null);
    }
    @Transactional
    public void enqueue(String path, String accountId) {
        if (path == null || path.isBlank()) return;
        PrivacyFileJob existing = em.createQuery("select j from PrivacyFileJob j where j.path=:path", PrivacyFileJob.class)
                .setParameter("path", path).setMaxResults(1).getResultStream().findFirst().orElse(null);
        if (existing != null) {
            if (existing.getAccountId() == null && accountId != null) existing.setAccountId(accountId);
            return;
        }
        String sql = em.getEntityManagerFactory().unwrap(org.hibernate.engine.spi.SessionFactoryImplementor.class)
                .getJdbcServices().getDialect().getClass().getSimpleName().contains("H2")
                ? "merge into privacy_file_jobs(id,path,account_id,attempts,created_at) key(path) select :id,:path,:account,0,:created where not exists (select 1 from privacy_file_jobs where path=:path)"
                : "insert into privacy_file_jobs(id,path,account_id,attempts,created_at) values (:id,:path,:account,0,:created) on conflict (path) do update set account_id=coalesce(privacy_file_jobs.account_id,excluded.account_id)";
        em.createNativeQuery(sql)
                .setParameter("id", java.util.UUID.randomUUID().toString())
                .setParameter("path", path).setParameter("account", accountId).setParameter("created", AppClock.now()).executeUpdate();
    }
}
