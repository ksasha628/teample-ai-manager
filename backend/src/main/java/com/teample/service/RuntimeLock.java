package com.teample.service;

import com.teample.entity.RuntimeMutex;
import jakarta.persistence.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import jakarta.annotation.PostConstruct;
import java.util.function.Supplier;

/** Short database transactions only; never hold this lock across provider calls. */
@Service
public class RuntimeLock {
    @PersistenceContext private EntityManager em;
    private final TransactionTemplate tx;
    public RuntimeLock(PlatformTransactionManager manager) {
        tx = new TransactionTemplate(manager);
        tx.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }
    @PostConstruct public void initialize() {
        try { tx.executeWithoutResult(s -> {
            if (em.find(RuntimeMutex.class, "admission") == null) {
                var row = new RuntimeMutex(); row.setId("admission"); em.persist(row); em.flush();
            }
        }); } catch (org.springframework.dao.DataIntegrityViolationException race) {
            // Another instance initialized the same singleton row.
        }
    }
    public <T> T run(Supplier<T> action) {
        return run("admission", action);
    }
    public <T> T run(String key, Supplier<T> action) {
        return tx.execute(s -> {
            String sql = em.getEntityManagerFactory().unwrap(org.hibernate.engine.spi.SessionFactoryImplementor.class)
                    .getJdbcServices().getDialect().getClass().getSimpleName().contains("H2")
                    ? "merge into runtime_mutexes(id) key(id) values (:id)"
                    : "insert into runtime_mutexes(id) values (:id) on conflict (id) do nothing";
            em.createNativeQuery(sql)
                    .setParameter("id", key).executeUpdate();
            em.find(RuntimeMutex.class, key, LockModeType.PESSIMISTIC_WRITE);
            return action.get();
        });
    }
    public static String hash(String value) {
        try { return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
